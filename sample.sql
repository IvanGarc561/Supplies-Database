
BEGIN;

INSERT INTO category (category_id, category_name) VALUES
    (1, 'Needles'),
    (2, 'Syringes'),
    (3, 'Clinic Supplies'),
    (4, 'Vaginal Speculum'),
    (5, 'Cabinet Supplies'),
    (6, 'Exam Room Supplies'),
    (7, 'Gloves'),
    (8, 'Other Supplies');

INSERT INTO supplier (supplier_id, name, supplier_phone, supplier_email) VALUES
    (1, 'Westbrook Medical Supply',      '951-555-0142', 'orders@westbrookmed.example'),    -- needles, syringes, cabinet supplies
    (2, 'Pacific Clinical Distributors', '213-555-0177', 'sales@pacificclinical.example'),  -- clinic supplies, speculums, test strips
    (3, 'Inland Health Wholesale',       '909-555-0119', 'desk@inlandhealth.example'),      -- gloves, linens, other supplies
    (4, 'Summit Safety Supply',          '619-555-0163', 'orders@summitsafety.example');

INSERT INTO role (role_id, name) VALUES
    (1, 'Student Assistant'),
    (2, 'Medical Staff'),
    (3, 'Administrator');

INSERT INTO staff (staff_id, name, role_id) VALUES
    (1, 'Priya Raman',    1),
    (2, 'Daniel Okafor',  1),
    (3, 'Mei Tanaka',     2),
    (4, 'Carlos Rivera',  2),
    (5, 'Helen Brooks',   3);

-- Item names are from the clinic supply list. unit_cost is synthetic it was generated using estimates on UCR Student Health Supplies Bill.
INSERT INTO item (item_id, name, unit, is_perishable, unit_cost, description, category_id, supplier_id) VALUES
    ( 1, '18g x 1 in',                      'each',    TRUE,   0.42, 'Needle',                   1, 1),
    ( 2, 'Vaginal Speculum - Medium',       'each',    TRUE,   1.85, 'Vaginal speculum, medium', 4, 2),
    ( 3, '22g x 1 1/2 in',                  'each',    TRUE,   0.18, 'Needle',                   1, 1),
    ( 4, '3cc',                             'each',    TRUE,   0.12, 'Syringe',                  2, 1),
    ( 5, '10cc',                            'each',    TRUE,   0.15, 'Syringe',                  2, 1),
    ( 6, 'Surgical Face Masks',             'each',    TRUE,   0.22, 'Face mask',                3, 2),
    ( 7, 'SaniCloth',                       'each',    TRUE,   0.35, 'Disinfecting wipe',        3, 2),
    ( 8, '23g x 1 Syringe w/ Needle 3cc',   'each',    TRUE,   0.14, 'Syringe with needle',      2, 1),
    ( 9, 'Alcohol Prep Pads - Medium',      'each',    TRUE,   0.09, 'Alcohol prep pad',         5, 1),
    (10, 'Hand Sanitizer',                  'bottle',  TRUE,   6.50, 'Hand sanitizer',           3, 2),
    (11, 'Suture Removal Tray',             'each',    TRUE,   4.10, 'Suture removal tray',      8, 3),
    (12, 'Vaginal Speculum - Small',        'each',    TRUE,   2.75, 'Vaginal speculum, small',  4, 2),
    (13, 'N95-1860',                        'box',     TRUE,  18.00, 'N95 respirator',           3, 2),
    (14, 'Multistix 10 SG',                 'bottle',  TRUE,  45.00, 'Urine test strips',        8, 2),
    (15, 'Bandages - Strip',                'each',    TRUE,   0.11, 'Adhesive bandage',         5, 1),
    (16, 'Non-Woven Sponges',               'pack',    TRUE,   5.20, 'Non-woven sponges',        8, 3),
    (17, 'Medium Gloves',                   'box',     FALSE,  8.75, 'Exam gloves',              7, 3),
    (18, 'Pillowcases',                     'pack',    FALSE,  3.40, 'Exam room pillowcases',    6, 3);

-- Purchasing
INSERT INTO purchaseorder (po_id, order_date, expected_date, received_date, status, supplier_id, staff_id) VALUES
    (1, CURRENT_DATE - 120, CURRENT_DATE - 113, CURRENT_DATE - 114, 'received',  1, 5),   -- a day early
    (2, CURRENT_DATE -  60, CURRENT_DATE -  53, CURRENT_DATE -  53, 'received',  1, 5),   -- on time
    (3, CURRENT_DATE -  90, CURRENT_DATE -  83, CURRENT_DATE -  78, 'received',  2, 5),   -- 5 days LATE
    (4, CURRENT_DATE -  30, CURRENT_DATE -  23, CURRENT_DATE -  25, 'received',  2, 3),   -- early
    (5, CURRENT_DATE -  45, CURRENT_DATE -  38, CURRENT_DATE -  38, 'received',  3, 5),   -- on time; one line short-shipped
    (6, CURRENT_DATE -  45, CURRENT_DATE -  38, CURRENT_DATE -  37, 'received',  1, 5),   -- 1 day late
    (7, CURRENT_DATE -   3, CURRENT_DATE +   4, NULL,               'pending',   2, 3),   -- still open, no lots yet
    (8, CURRENT_DATE -  40, CURRENT_DATE -  33, NULL,               'cancelled', 3, 5);   -- cancelled, never received

INSERT INTO purchaseorderline (po_id, item_id, quantity_ordered) VALUES
    (1,  1, 500), (1,  3, 600), (1,  8, 400), (1,  9, 300),
    (2,  3, 400), (2,  4, 300), (2,  5, 300), (2, 15, 200),
    (3,  6, 200), (3,  7, 200), (3, 10,  40), (3, 13,  30),
    (4,  2, 200), (4,  7, 200), (4, 12, 120), (4, 14,  10),
    (5, 11,  60), (5, 16,  60), (5, 17,  40), (5, 18,  60),   -- item 16: 60 ordered, 50 received (partial)
    (6,  1, 300),
    (7,  6, 150), (7, 10,  20),
    (8, 17,  20);

INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id) VALUES
    ( 1, 'ND-2411A', CURRENT_DATE + 200, 500,   0.40,  1, 1),
    ( 2, 'ND-5501',  CURRENT_DATE +  25, 600,   0.17,  3, 1),   -- expires within 30 days
    ( 3, 'SN-8830',  CURRENT_DATE + 300, 400,   0.13,  8, 1),
    ( 4, 'AP-1022',  CURRENT_DATE + 400, 300,   0.08,  9, 1),
    ( 5, 'ND-5617',  CURRENT_DATE + 320, 400,   0.18,  3, 2),
    ( 6, 'SY-3090',  CURRENT_DATE + 250, 300,   0.11,  4, 2),
    ( 7, 'SY-7745',  CURRENT_DATE + 280, 300,   0.14,  5, 2),
    ( 8, 'BD-2206',  CURRENT_DATE + 340, 200,   0.10, 15, 2),   -- never used
    ( 9, 'FM-6614',  CURRENT_DATE + 180, 200,   0.21,  6, 3),
    (10, 'SC-4402',  CURRENT_DATE -  10, 200,   0.33,  7, 3),   -- EXPIRED
    (11, 'HS-0915',  CURRENT_DATE + 150,  40,   6.20, 10, 3),
    (12, 'NR-7781',  CURRENT_DATE +  90,  30,  17.50, 13, 3),
    (13, 'VS-1183',  CURRENT_DATE + 365, 200,   1.80,  2, 4),
    (14, 'VS-5540',  CURRENT_DATE + 270, 120,   2.70, 12, 4),   -- never used
    (15, 'MS-9002',  CURRENT_DATE +  15,  10,  44.00, 14, 4),   -- expires within 30 days
    (16, 'SC-4519',  CURRENT_DATE + 330, 200,   0.34,  7, 4),   -- never used
    (17, 'SR-3307',  CURRENT_DATE + 210,  60,   4.00, 11, 5),   -- never used
    (18, 'NW-6120',  CURRENT_DATE + 190,  50,   5.00, 16, 5),   -- never used
    (19, 'ND-2502B', CURRENT_DATE + 400, 300,   0.41,  1, 6),   -- never used
    (20, 'GL-0447',  CURRENT_DATE + 1825,  40,   8.50, 17, 5),   -- gloves: never used
    (21, 'PC-1290',  CURRENT_DATE + 1825,  60,   3.25, 18, 5);   -- pillowcases: never used


INSERT INTO location (location_id, name, location_type) VALUES
    (1, 'Central Pharmacy',  'central'),
    (2, 'ICU Cabinet',       'unit_cabinet'),
    (3, 'ER Cabinet',        'unit_cabinet'),
    (4, 'Med-Surg Cabinet',  'unit_cabinet'),
    (5, 'Oncology Cabinet',  'unit_cabinet');


-- One row per lot held at each location; lots with 0 units left are kept.
-- Cabinets: quantity = restocked - removed.
-- Central Pharmacy: quantity = received - restocked out to cabinets - removed from central.
INSERT INTO inventory (location_id, lot_id, quantity) VALUES
    -- Central Pharmacy: 3402 units
    (1,  1, 400), (1,  2, 380), (1,  3, 220), (1,  4, 140),
    (1,  5, 350), (1,  6, 220), (1,  7, 200), (1,  8, 200),
    (1,  9, 130), (1, 10, 140), (1, 11,  28), (1, 12,  10),
    (1, 13, 150), (1, 14, 120), (1, 15,   4), (1, 16, 200),
    (1, 17,  60), (1, 18,  50), (1, 19, 300), (1, 20,  40),
    (1, 21,  60),
    -- ICU Cabinet: 240 units
    (2,  1,  40), (2,  2,   0), (2,  3,  80), (2,  4,  40),
    (2,  5,  40), (2,  9,  40),
    -- ER Cabinet: 180 units
    (3,  6,  80), (3,  7,  80), (3,  9,  10), (3, 11,  10),
    -- Med-Surg Cabinet: 340 units
    (4,  2, 140), (4,  3,  80), (4,  4,  70), (4, 10,   0),
    (4, 13,  50),
    -- Oncology Cabinet: 23 units
    (5, 12,  18), (5, 15,   5);


-- Transfers. 'restock' = central pharmacy to the receiving location (1-8).
-- 'remove' = taken out of the location: dispenses (9-19), expired disposal (20), damage (21).
INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id) VALUES
    ( 1, (CURRENT_DATE - 110) + TIME '08:30', 'restock', 3, 2),
    ( 2, (CURRENT_DATE - 108) + TIME '09:10', 'restock', 4, 4),
    ( 3, (CURRENT_DATE -  52) + TIME '10:00', 'restock', 3, 3),
    ( 4, (CURRENT_DATE -  50) + TIME '08:45', 'restock', 4, 2),
    ( 5, (CURRENT_DATE -  70) + TIME '13:20', 'restock', 3, 5),
    ( 6, (CURRENT_DATE -  25) + TIME '11:05', 'restock', 4, 5),
    ( 7, (CURRENT_DATE -  24) + TIME '14:40', 'restock', 3, 4),
    ( 8, (CURRENT_DATE -  40) + TIME '09:55', 'restock', 4, 3),
    ( 9, (CURRENT_DATE - 20) + TIME '08:40', 'remove', 1, 2),
    (10, (CURRENT_DATE - 18) + TIME '10:05', 'remove', 1, 2),
    (11, (CURRENT_DATE - 15) + TIME '10:50', 'remove', 2, 4),
    (12, (CURRENT_DATE - 12) + TIME '13:25', 'remove', 2, 4),
    (13, (CURRENT_DATE -  9) + TIME '21:55', 'remove', 1, 3),
    (14, (CURRENT_DATE -  7) + TIME '08:20', 'remove', 2, 5),
    (15, (CURRENT_DATE -  6) + TIME '11:45', 'remove', 1, 4),
    (16, (CURRENT_DATE -  5) + TIME '16:10', 'remove', 2, 3),
    (17, (CURRENT_DATE -  3) + TIME '08:50', 'remove', 1, 2),
    (18, (CURRENT_DATE -  2) + TIME '09:30', 'remove', 2, 5),
    (19, (CURRENT_DATE - 45) + TIME '11:00', 'remove', 1, 2),
    (20, (CURRENT_DATE -  8) + TIME '14:15', 'remove', 3, 4),
    (21, (CURRENT_DATE - 30) + TIME '15:35', 'remove', 4, 1);

INSERT INTO transferline (transfer_id, lot_id, quantity) VALUES
    ( 1,  1, 100), ( 1,  2,  20), ( 1,  3,  80), ( 1,  4,  60),
    ( 2,  2, 200), ( 2,  3, 100), ( 2,  4, 100),
    ( 3,  6,  80), ( 3,  7, 100),
    ( 4,  5,  50), ( 4,  9,  40),
    ( 5, 12,  20),
    ( 6, 15,   6),
    ( 7, 10,  60), ( 7, 13,  50),
    ( 8,  9,  30), ( 8, 11,  10),
    ( 9,  2,  20), ( 9,  5,  10),
    (10,  1,  30),
    (11,  3,  20),
    (12,  4,  30),
    (13,  9,  20),
    (14, 12,   2),
    (15,  2,  60),
    (16,  7,  20),
    (17,  4,  20),
    (18, 15,   1),
    (19,  1,  30),
    (20, 10,  60),
    (21, 11,   2);


INSERT INTO parlevel (item_id, location_id, min_lvl, target_lvl) VALUES
    ( 1, 1, 200, 800),
    ( 3, 1, 300, 800),
    ( 1, 2,  30, 100),
    ( 3, 2,  60, 120),      -- BELOW MIN: 40 unexpired units at ICU
    ( 9, 2,  30, 100),
    ( 4, 3,  40, 100),
    ( 5, 3,  50, 120),
    ( 6, 3,  20,  60),      -- BELOW MIN: 10 units at ER
    ( 7, 4,  30,  90),      -- BELOW MIN: 0 unexpired units at Med-Surg
    ( 8, 4,  40, 120),
    (13, 5,  10,  25),
    (14, 5,   4,   8);


COMMIT;