-- ======================================================================
-- Part E: Indexing and performance analysis
--
-- Run with ./run_performance.sh. It builds a SEPARATE database (perf_DB)
-- from schema.sql + sample.sql and then runs this file, so the project
-- database is never filled with test data.
--
-- Steps:
--   1. Drop the secondary indexes from schema.sql (primary keys stay).
--   2. Load a large synthetic dataset (about 2.6 million rows).
--   3. Run three queries with EXPLAIN ANALYZE, without indexes.
--   4. Create the indexes.
--   5. Run the same three queries again and compare.
--   6. Measure the extra cost an index adds to inserts.
--
-- The three queries:
--   Q1  Report 7       usage history at one location, last 7 days   idx_transfer_location_time
--   Q2  Lots expiring in the next 30 days (not yet expired)               idx_lot_exp_date
--   Q3  Report 9       expired AND expiring stock                   idx_lot_exp_date
--       (expected NOT to use the index: it matches almost half the lots)
-- ======================================================================

\set ON_ERROR_STOP on
\pset pager off

-- Refuse to run anywhere but a performance database.
DO $$
BEGIN
  IF current_database() NOT ILIKE '%perf%' THEN
    RAISE EXCEPTION 'performance.sql loads millions of rows; run it on perf_DB, not %', current_database();
  END IF;
END $$;


\echo
\echo ================================================================
\echo  STEP 1: drop the secondary indexes (primary keys are kept)
\echo ================================================================
DROP INDEX IF EXISTS idx_lot_exp_date, idx_lot_item_exp, idx_lot_po, idx_inventory_lot,
                     idx_transfer_location_time, idx_transferline_lot, idx_po_supplier,
                     idx_poline_item, idx_parlevel_location;


\echo
\echo ================================================================
\echo  STEP 2: load a large dataset
\echo ================================================================
\timing on

-- Reproducible random numbers
SELECT setseed(0.166);

-- 195 more unit cabinets: 200 locations in total
INSERT INTO location (location_id, name, location_type)
SELECT 5 + g, 'Cabinet ' || g, 'unit_cabinet'
FROM generate_series(1, 195) g;

-- 2,000 more items spread over the 8 categories and 4 suppliers
INSERT INTO item (item_id, name, unit, is_perishable, unit_cost, description, category_id, supplier_id)
SELECT 18 + g, 'Synthetic item ' || g, 'each', (g % 3 <> 0),
       round((0.05 + random() * 20)::numeric, 2), 'Generated for performance testing',
       1 + g % 8, 1 + g % 4
FROM generate_series(1, 2000) g;

-- 100,000 purchase orders over the last 3 years, mostly received,
-- 7 days expected lead time, delivered 3 to 10 days after ordering.
INSERT INTO purchaseorder (po_id, order_date, expected_date, received_date, status, supplier_id, staff_id)
SELECT 100 + g, d, d + 7,
       CASE WHEN g % 20 = 0 THEN NULL ELSE d + 3 + (g % 8) END,
       CASE WHEN g % 20 = 0 THEN 'cancelled' ELSE 'received' END,
       1 + g % 4, 5
FROM (SELECT g, CURRENT_DATE - 15 - (g % 1080) AS d FROM generate_series(1, 100000) g) x;

-- 3 different items on every order: 300,000 order lines
INSERT INTO purchaseorderline (po_id, item_id, quantity_ordered)
SELECT po.po_id, ((po.po_id * 7 + j * 601) % 2018) + 1, 20 + (po.po_id + j) % 200
FROM purchaseorder po CROSS JOIN generate_series(0, 2) j
WHERE po.po_id > 100 AND po.status = 'received';

-- One lot per order line on a received order (285,000 lots).
-- Shelf life 180 to 1,080 days, so most old lots have expired and only a
-- small fraction expire within the next 30 days.
INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id)
SELECT 1000 + row_number() OVER (ORDER BY pol.po_id, pol.item_id),
       'P' || pol.po_id || '-' || pol.item_id,
       po.received_date + 180 + ((pol.po_id * 13 + pol.item_id) % 900),
       pol.quantity_ordered, i.unit_cost, pol.item_id, pol.po_id
FROM purchaseorderline pol
JOIN purchaseorder po ON po.po_id = pol.po_id
JOIN item i ON i.item_id = pol.item_id
WHERE pol.po_id > 100;

-- Every lot is held at Central Pharmacy and one cabinet: 570,000 inventory rows.
-- Many quantities are 0 (used up), as on a real shelf history.
INSERT INTO inventory (location_id, lot_id, quantity)
SELECT 1, lot_id, (lot_id * 7) % 40 FROM lot WHERE lot_id >= 1000
UNION ALL
SELECT 2 + lot_id % 199, lot_id, (lot_id * 11) % 25 FROM lot WHERE lot_id >= 1000;

-- 1,000,000 transfers over the last 3 years at random locations, by the 5 staff
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id)
SELECT 1000 + g,
       LOCALTIMESTAMP - (random() * INTERVAL '1095 days'),
       CASE WHEN g % 3 = 0 THEN 'restock' ELSE 'remove' END,
       1 + g % 5,
       1 + (random() * 199)::int
FROM generate_series(1, 1000000) g;

-- One line per transfer, for a random generated lot
INSERT INTO transferline (transfer_id, lot_id, quantity)
SELECT t.transfer_id,
       1001 + (random() * ((SELECT MAX(lot_id) FROM lot) - 1001))::int,
       1 + (random() * 20)::int
FROM transfer t WHERE t.transfer_id >= 1000;

\timing off

-- Fresh statistics so the planner knows the new table sizes
ANALYZE;

\echo
\echo Row counts after loading:
SELECT 'location' AS table_name, COUNT(*) AS rows FROM location
UNION ALL SELECT 'item',              COUNT(*) FROM item
UNION ALL SELECT 'purchaseorder',     COUNT(*) FROM purchaseorder
UNION ALL SELECT 'purchaseorderline', COUNT(*) FROM purchaseorderline
UNION ALL SELECT 'lot',               COUNT(*) FROM lot
UNION ALL SELECT 'inventory',         COUNT(*) FROM inventory
UNION ALL SELECT 'transfer',          COUNT(*) FROM transfer
UNION ALL SELECT 'transferline',      COUNT(*) FROM transferline;

\echo
\echo How selective each query is:
SELECT
  (SELECT COUNT(*) FROM lot WHERE exp_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 30) AS lots_next_30d,
  (SELECT COUNT(*) FROM lot WHERE exp_date <= CURRENT_DATE + 30)                   AS lots_expired_or_30d,
  (SELECT COUNT(*) FROM lot)                                                       AS lots_total,
  (SELECT COUNT(*) FROM transfer WHERE location_id = 37
                                   AND transfer_time >= CURRENT_DATE - 7)          AS transfers_loc37_7d,
  (SELECT COUNT(*) FROM transfer)                                                  AS transfers_total;


-- ----------------------------------------------------------------------
-- The three queries, exactly as the application runs them
-- (with the user's parameters filled in: 30 days, location 37 / 7 days).
-- Each is run once without EXPLAIN first so the data is in cache and
-- the before/after times are comparable.
-- ----------------------------------------------------------------------

-- Q1: Report 7, exactly as the app runs it (location 37, last 7 days)
\set q1 'SELECT to_char(t.transfer_time, ''YYYY-MM-DD HH24:MI'') AS time, t.transfer_type AS type, loc.name AS location, i.name AS item, c.category_name AS category, lt.lot_number AS lot, tl.quantity, st.name AS staff, r.name AS role FROM transfer t JOIN transferline tl ON tl.transfer_id = t.transfer_id JOIN lot lt ON lt.lot_id = tl.lot_id JOIN item i ON i.item_id = lt.item_id JOIN category c ON c.category_id = i.category_id JOIN location loc ON loc.location_id = t.location_id JOIN staff st ON st.staff_id = t.staff_id JOIN role r ON r.role_id = st.role_id WHERE t.transfer_time >= CURRENT_DATE - 7 AND (37 = 0 OR t.location_id = 37) ORDER BY t.transfer_time DESC, i.name'

-- Q2: stock that has NOT expired yet but will within 30 days
\set q2 'SELECT loc.name AS location, i.name AS item, lt.lot_number AS lot, lt.exp_date, inv.quantity, (inv.quantity * lt.unit_cost)::NUMERIC(12,2) AS value_at_risk FROM inventory inv JOIN lot lt ON lt.lot_id = inv.lot_id JOIN item i ON i.item_id = lt.item_id JOIN location loc ON loc.location_id = inv.location_id WHERE inv.quantity > 0 AND lt.exp_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 30 ORDER BY lt.exp_date, loc.name'

-- Q3: Report 9, exactly as the app runs it (30 days): includes everything already expired
\set q3 'SELECT loc.name AS location, i.name AS item, lt.lot_number AS lot, lt.exp_date, CASE WHEN lt.exp_date < CURRENT_DATE THEN ''EXPIRED'' ELSE ''in '' || (lt.exp_date - CURRENT_DATE) || '' days'' END AS status, inv.quantity, (inv.quantity * lt.unit_cost)::NUMERIC(12,2) AS value_at_risk FROM inventory inv JOIN lot lt ON lt.lot_id = inv.lot_id JOIN item i ON i.item_id = lt.item_id JOIN location loc ON loc.location_id = inv.location_id WHERE inv.quantity > 0 AND lt.exp_date <= CURRENT_DATE + 30 ORDER BY lt.exp_date, loc.name'


\echo
\echo ================================================================
\echo  STEP 3: BEFORE indexing
\echo ================================================================
\o /dev/null
:q1;
:q2;
:q3;
\o

\echo
\echo ---- Q1 (Report 7: last 7 days of transfers at location 37) - NO INDEX ----
EXPLAIN (ANALYZE, BUFFERS) :q1;

\echo
\echo ---- Q2 (lots expiring in the next 30 days, not yet expired) - NO INDEX ----
EXPLAIN (ANALYZE, BUFFERS) :q2;

\echo
\echo ---- Q3 (Report 9: expired + expiring within 30 days) - NO INDEX ----
EXPLAIN (ANALYZE, BUFFERS) :q3;


\echo
\echo ================================================================
\echo  STEP 4: create the indexes
\echo ================================================================
\timing on
-- Q1: one location's transfers in a time range: equality column first, range column second.
CREATE INDEX idx_transfer_location_time ON transfer (location_id, transfer_time);
-- Q2 and Q3: lots by expiration date.
CREATE INDEX idx_lot_exp_date ON lot (exp_date);
-- Where a given lot is stored (the inventory primary key is (location_id, lot_id),
-- which cannot look up by lot_id alone). Lets the planner try a nested loop for Q2.
CREATE INDEX idx_inventory_lot ON inventory (lot_id);
\timing off
ANALYZE;

\echo
\echo Index sizes (the storage cost of each index):
SELECT c.relname AS index_name, t.relname AS on_table,
       pg_size_pretty(pg_relation_size(c.oid))   AS index_size,
       pg_size_pretty(pg_relation_size(t.oid))   AS table_size
FROM pg_class c
JOIN pg_index x ON x.indexrelid = c.oid
JOIN pg_class t ON t.oid = x.indrelid
WHERE c.relname IN ('idx_lot_exp_date', 'idx_inventory_lot', 'idx_transfer_location_time')
ORDER BY c.relname;


\echo
\echo ================================================================
\echo  STEP 5: AFTER indexing
\echo ================================================================
\o /dev/null
:q1;
:q2;
:q3;
\o

\echo
\echo ---- Q1 (Report 7) - WITH idx_transfer_location_time ----
EXPLAIN (ANALYZE, BUFFERS) :q1;

\echo
\echo ---- Q2 (next 30 days) - WITH idx_lot_exp_date ----
EXPLAIN (ANALYZE, BUFFERS) :q2;

\echo
\echo ---- Q3 (Report 9) - WITH idx_lot_exp_date ----
EXPLAIN (ANALYZE, BUFFERS) :q3;


\echo
\echo ================================================================
\echo  STEP 6: write cost of an index
\echo  Insert 200,000 transfers with and without idx_transfer_location_time
\echo ================================================================
\timing on
\echo With the index:
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id)
SELECT 2000000 + g, LOCALTIMESTAMP - (random() * INTERVAL '1095 days'), 'remove', 1, 1 + (random() * 199)::int
FROM generate_series(1, 200000) g;
\timing off
DELETE FROM transfer WHERE transfer_id > 2000000;
DROP INDEX idx_transfer_location_time;
VACUUM transfer;
\timing on
\echo Without the index:
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id)
SELECT 2000000 + g, LOCALTIMESTAMP - (random() * INTERVAL '1095 days'), 'remove', 1, 1 + (random() * 199)::int
FROM generate_series(1, 200000) g;
\timing off
DELETE FROM transfer WHERE transfer_id > 2000000;
CREATE INDEX idx_transfer_location_time ON transfer (location_id, transfer_time);

\echo
\echo Done.
