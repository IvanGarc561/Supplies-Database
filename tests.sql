
-- Run after schema.sql, sample.sql and triggers.sql:
-- Part 1 shows the sample data loaded into every table.
-- Part 2 tries 18 things the database must REFUSE.
-- Part 3 checks the triggers (1 more ERROR expected), then undoes its changes.
-- Every INSERT gives an explicit id, so each test fails only for the rule it checks.


\echo  PART 1: the sample data loaded 
\echo Every table should have rows.

SELECT 'category' AS table_name, COUNT(*) AS rows FROM category
UNION ALL SELECT 'supplier',          COUNT(*) FROM supplier
UNION ALL SELECT 'role',              COUNT(*) FROM role
UNION ALL SELECT 'staff',             COUNT(*) FROM staff
UNION ALL SELECT 'item',              COUNT(*) FROM item
UNION ALL SELECT 'purchaseorder',     COUNT(*) FROM purchaseorder
UNION ALL SELECT 'purchaseorderline', COUNT(*) FROM purchaseorderline
UNION ALL SELECT 'lot',               COUNT(*) FROM lot
UNION ALL SELECT 'location',          COUNT(*) FROM location
UNION ALL SELECT 'inventory',         COUNT(*) FROM inventory
UNION ALL SELECT 'transfer',          COUNT(*) FROM transfer
UNION ALL SELECT 'transferline',      COUNT(*) FROM transferline
UNION ALL SELECT 'parlevel',          COUNT(*) FROM parlevel;


\echo
\echo  PART 2: things the database must refuse (18 ERRORs expected) 

\echo
\echo T1. Inventory quantity cannot go below zero
-- The Oncology Cabinet (location 5) holds 18 units of lot 12. Taking 50 would leave -32.
UPDATE inventory IV SET quantity = IV.quantity - 50
WHERE IV.location_id = 5 AND IV.lot_id = 12;

\echo
\echo T2. A transfer must be either a remove or a restock
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id)
VALUES (100, CURRENT_TIMESTAMP, 'borrowed', 3, 2);

\echo
\echo T3. An item must have a name
INSERT INTO item (item_id, name, unit, is_perishable, unit_cost, description, category_id, supplier_id)
VALUES (100, NULL, 'each', TRUE, 0.10, 'No name', 1, 1);

\echo
\echo T4. A lot must be for an item that exists
-- There is no item 999.
INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id)
VALUES (100, 'XX-0001', CURRENT_DATE + 100, 50, 1.00, 999, 1);

\echo
\echo T5. An item cannot have a negative cost
INSERT INTO item (item_id, name, unit, is_perishable, unit_cost, description, category_id, supplier_id)
VALUES (101, 'Large Gloves', 'box', FALSE, -8.75, 'Exam gloves', 7, 3);

\echo
\echo T6. An item still in use cannot be deleted
-- Item 1 (18g x 1 in needle) has purchase order lines, lots and par levels pointing at it.
DELETE FROM item I WHERE I.item_id = 1;

\echo
\echo T7. A transfer must go to a location that exists
-- There is no location 999.
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id)
VALUES (101, CURRENT_TIMESTAMP, 'restock', 3, 999);

\echo
\echo T8. A target level cannot be below the minimum level
INSERT INTO parlevel (item_id, location_id, min_lvl, target_lvl)
VALUES (2, 4, 50, 20);

\echo
\echo T9. A transfer line must point to a lot that exists
-- There is no lot 999.
INSERT INTO transferline (transfer_id, lot_id, quantity)
VALUES (9, 999, 5);

\echo
\echo T10. A transfer line must belong to a transfer that exists
-- There is no transfer 999.
INSERT INTO transferline (transfer_id, lot_id, quantity)
VALUES (999, 1, 5);

\echo
\echo T11. A received purchase order must keep its received date
-- Purchase order 1 is received; clearing its date would break that.
UPDATE purchaseorder PO SET received_date = NULL WHERE PO.po_id = 1;

\echo
\echo T12. Two rows cannot share a primary key
-- Category 1 (Needles) already exists.
INSERT INTO category (category_id, category_name) VALUES (1, 'Duplicate');

\echo
\echo T13. A purchase order cannot be expected before it was ordered
-- Purchase order 1 was ordered 120 days ago.
UPDATE purchaseorder PO SET expected_date = PO.order_date - 1 WHERE PO.po_id = 1;

\echo
\echo T14. A purchase order cannot be received before it was ordered
UPDATE purchaseorder PO SET received_date = PO.order_date - 1 WHERE PO.po_id = 1;

\echo
\echo T15. Only a received purchase order can have a received date
-- Purchase order 1 has a received date, so it cannot be marked cancelled.
UPDATE purchaseorder PO SET status = 'cancelled' WHERE PO.po_id = 1;

\echo
\echo T16. A lot must be for an item ordered on its purchase order
-- Item 18 (Pillowcases) exists, but purchase order 1 did not order it.
INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id)
VALUES (101, 'XX-0002', CURRENT_DATE + 100, 10, 3.25, 18, 1);

\echo
\echo T17. A location type must be central or unit_cabinet
UPDATE location LO SET location_type = 'closet' WHERE LO.location_id = 2;

\echo
\echo T18. A name cannot be blank
-- Only spaces; NOT NULL alone would allow this.
INSERT INTO category (category_id, category_name) VALUES (100, '   ');

\echo
\echo Check: nothing above changed the data
\echo Expect 18 items, 21 lots, 21 transfers, 23 units at the Oncology Cabinet,
\echo 6 received purchase orders and 4 unit cabinets.
SELECT (SELECT COUNT(*) FROM item) AS items,
    (SELECT COUNT(*) FROM lot) AS lots,
    (SELECT COUNT(*) FROM purchaseorder WHERE status = 'received') AS received_pos,
    (SELECT COUNT(*) FROM location WHERE location_type = 'unit_cabinet') AS cabinets,
    (SELECT COUNT(*) FROM transfer) AS transfers,
-- Sum of inventory after all changes must be 23
    (SELECT SUM(IV.quantity) FROM inventory IV WHERE IV.location_id = 5) AS oncology_qty;


\echo
\echo  PART 3: triggers (1 ERROR expected) 
\echo Login times are given explicitly so the results do not depend on when this runs.
\echo Everything after G1 runs in one transaction that is rolled back at the end.

\echo
\echo G1. A login by a staff id that does not exist is refused
INSERT INTO login_log (staff_id, login_time) VALUES (999, TIMESTAMP '2026-12-02 10:00');

\echo
\echo G2. The refused updates in Part 2 left nothing in the inventory log
\echo Expect 0 rows logged.
SELECT COUNT(*) AS rows_logged FROM inventory_log;

BEGIN;

\echo
\echo G3. Logins: only non-administrators outside Mon-Fri 7:00-19:00 are flagged
\echo Expect 3 WARNINGs and after_hours = t on logins 2, 3 and 4 only.
-- 2026-12-02 is a Wednesday; 2026-12-05 is a Saturday.
INSERT INTO login_log (login_id, staff_id, login_time) VALUES
    (1, 1, TIMESTAMP '2026-12-02 10:00'),   -- Student Assistant, weekday daytime: OK
    (2, 3, TIMESTAMP '2026-12-02 22:30'),   -- Medical Staff, weeknight: FLAGGED
    (3, 1, TIMESTAMP '2026-12-05 10:00'),   -- Student Assistant, Saturday: FLAGGED
    (4, 2, TIMESTAMP '2026-12-02 06:59'),   -- Student Assistant, one minute early: FLAGGED
    (5, 4, TIMESTAMP '2026-12-02 18:59'),   -- Medical Staff, last minute of the day: OK
    (6, 5, TIMESTAMP '2026-12-05 23:00');   -- Administrator, Saturday night: OK (never flagged)
SELECT LL.login_id, S.name, R.name AS role,
       to_char(LL.login_time, 'Dy HH24:MI') AS login_time, LL.after_hours
FROM login_log LL
JOIN staff S ON S.staff_id = LL.staff_id
JOIN role R  ON R.role_id = S.role_id
ORDER BY LL.login_id;

\echo
\echo G4. Inventory changes are logged with how much was added or removed
-- The program records who is logged in this way at login. Staff 3 = Mei Tanaka.
SELECT set_config('app.staff_id', '3', true) AS logged_in_staff;
-- Removed: 5 units of lot 12 from the Oncology Cabinet (18 -> 13)
UPDATE inventory IV SET quantity = IV.quantity - 5 WHERE IV.location_id = 5 AND IV.lot_id = 12;
-- Added: 10 units of lot 1 to the ICU Cabinet (40 -> 50)
UPDATE inventory IV SET quantity = IV.quantity + 10 WHERE IV.location_id = 2 AND IV.lot_id = 1;
-- Not a change: quantities stay the same, so nothing is logged
UPDATE inventory IV SET quantity = IV.quantity WHERE IV.location_id = 1;
-- Added: a new lot at the ER Cabinet (0 -> 25), then removed by deleting the row (25 -> 0)
INSERT INTO inventory (location_id, lot_id, quantity) VALUES (3, 1, 25);
DELETE FROM inventory IV WHERE IV.location_id = 3 AND IV.lot_id = 1;
\echo Expect 4 rows: removed -5, added +10, added +25, removed -25, all by staff 3.
SELECT IL.action, LO.name AS location, IL.lot_id, IL.old_quantity, IL.new_quantity,
       IL.change, IL.staff_id
FROM inventory_log IL
JOIN location LO ON LO.location_id = IL.location_id
ORDER BY IL.log_id;

ROLLBACK;

\echo
\echo Check: Part 3 was rolled back
\echo Expect 0 logins, 0 inventory log rows and 23 units at the Oncology Cabinet.
SELECT (SELECT COUNT(*) FROM login_log) AS logins,
    (SELECT COUNT(*) FROM inventory_log) AS inventory_log_rows,
    (SELECT SUM(IV.quantity) FROM inventory IV WHERE IV.location_id = 5) AS oncology_qty;
