
-- Run after schema.sql and sample.sql:
--     psql -d ucrshsinventory -f tests.sql > test_output.txt 2>&1
-- Part 1 shows the sample data loaded into every table.
-- Part 2 tries 18 things the database must REFUSE.
-- Every INSERT gives an explicit id, so each test fails only for the rule it checks.


\echo ===== PART 1: the sample data loaded =====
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
\echo ===== PART 2: things the database must refuse (18 ERRORs expected) =====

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
\echo ===== Check: nothing above changed the data =====
\echo Expect 18 items, 21 lots, 21 transfers, 23 units at the Oncology Cabinet,
\echo 5 received purchase orders and 4 unit cabinets.
SELECT (SELECT COUNT(*) FROM item) AS items,
    (SELECT COUNT(*) FROM lot) AS lots,
    (SELECT COUNT(*) FROM purchaseorder WHERE status = 'received') AS received_pos,
    (SELECT COUNT(*) FROM location WHERE location_type = 'unit_cabinet') AS cabinets,
    (SELECT COUNT(*) FROM transfer) AS transfers,
    (SELECT SUM(IV.quantity) FROM inventory IV WHERE IV.location_id = 5) AS oncology_qty;
