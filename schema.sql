
DROP TABLE IF EXISTS
    SUPPLIER, ROLE, STAFF, PURCHASEORDER, CATEGORY, ITEM, PURCHASEORDERLINE,
    LOT, LOCATION, INVENTORY, TRANSFER, TRANSFERLINE, PARLEVEL
CASCADE;
CREATE TABLE SUPPLIER
(
  supplier_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  supplier_phone VARCHAR(20) NOT NULL UNIQUE,
  supplier_email VARCHAR(100) NOT NULL UNIQUE,
  CONSTRAINT supplier_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE ROLE
(
  role_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(50) NOT NULL UNIQUE,
  CONSTRAINT role_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE STAFF
(
  staff_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(100) NOT NULL ,
  role_id INT NOT NULL,
  FOREIGN KEY (role_id) REFERENCES ROLE(role_id),
  CONSTRAINT staff_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE PURCHASEORDER
(
  po_id INT NOT NULL UNIQUE PRIMARY KEY,
  order_date DATE NOT NULL,
  expected_date DATE NOT NULL,
  received_date DATE,
  status VARCHAR(20) NOT NULL CHECK (status IN ('pending', 'received', 'cancelled')),
  supplier_id INT NOT NULL,
  staff_id INT NOT NULL,
  FOREIGN KEY (supplier_id) REFERENCES SUPPLIER(supplier_id),
  FOREIGN KEY (staff_id) REFERENCES STAFF(staff_id),
  CHECK (status <> 'received' OR received_date IS NOT NULL),
  -- Only a received order has a received date (not pending or cancelled ones).
  CONSTRAINT po_received_date_only_if_received CHECK (status = 'received' OR received_date IS NULL),
  CONSTRAINT po_expected_after_order CHECK (expected_date >= order_date),
  CONSTRAINT po_received_after_order CHECK (received_date IS NULL OR received_date >= order_date)
);

CREATE TABLE CATEGORY
(
  category_id INT NOT NULL UNIQUE PRIMARY KEY,
  category_name VARCHAR(50) NOT NULL UNIQUE,
  CONSTRAINT category_name_not_blank CHECK (btrim(category_name) <> '')
);

CREATE TABLE ITEM
(
  item_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  unit VARCHAR(20) NOT NULL,
  is_perishable BOOLEAN NOT NULL,
  unit_cost NUMERIC(10, 2) NOT NULL CHECK (unit_cost >= 0),
  description TEXT NOT NULL,
  category_id INT NOT NULL,
  supplier_id INT NOT NULL,
  FOREIGN KEY (category_id) REFERENCES CATEGORY(category_id),
  FOREIGN KEY (supplier_id) REFERENCES SUPPLIER(supplier_id),
  CONSTRAINT item_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE PURCHASEORDERLINE
(
  quantity_ordered INT NOT NULL CHECK (quantity_ordered > 0),
  po_id INT NOT NULL,
  item_id INT NOT NULL,
  PRIMARY KEY (po_id, item_id),
  FOREIGN KEY (po_id) REFERENCES PURCHASEORDER(po_id),
  FOREIGN KEY (item_id) REFERENCES ITEM(item_id)
);

CREATE TABLE LOT
(
  lot_id INT NOT NULL UNIQUE PRIMARY KEY,
  lot_number VARCHAR(30) NOT NULL UNIQUE,
  exp_date DATE NOT NULL,
  quantity_received INT NOT NULL CHECK (quantity_received > 0),
  unit_cost NUMERIC(10, 2) NOT NULL CHECK (unit_cost >= 0),
  item_id INT NOT NULL,
  po_id INT NOT NULL,
  FOREIGN KEY (item_id) REFERENCES ITEM(item_id),
  FOREIGN KEY (po_id) REFERENCES PURCHASEORDER(po_id),
  -- A lot can only be received for an item that was ordered on that purchase order.
  CONSTRAINT lot_item_on_po FOREIGN KEY (po_id, item_id)
      REFERENCES PURCHASEORDERLINE(po_id, item_id),
  CONSTRAINT lot_number_not_blank CHECK (btrim(lot_number) <> '')
);


CREATE TABLE LOCATION (
  location_id   INT PRIMARY KEY,
  name          VARCHAR(100) NOT NULL UNIQUE,
  location_type VARCHAR(30) NOT NULL
      CONSTRAINT location_type_valid CHECK (location_type IN ('central', 'unit_cabinet')),
  CONSTRAINT location_name_not_blank CHECK (btrim(name) <> '')
);

CREATE TABLE INVENTORY (
  location_id INT NOT NULL,
  lot_id      INT NOT NULL,
  quantity    INT NOT NULL CHECK (quantity >= 0),
  PRIMARY KEY (location_id, lot_id),
  FOREIGN KEY (location_id) REFERENCES LOCATION(location_Id),
  FOREIGN KEY (lot_id) REFERENCES LOT(lot_id)
);

CREATE TABLE TRANSFER
(
  transfer_id INT NOT NULL UNIQUE PRIMARY KEY,
  transfer_time TIMESTAMP NOT NULL,
  transfer_type VARCHAR(10) NOT NULL CHECK (transfer_type IN ('remove', 'restock')),
  staff_id INT NOT NULL,
  location_id INT NOT NULL,
  FOREIGN KEY (staff_id) REFERENCES STAFF(staff_id),
  FOREIGN KEY (location_id) REFERENCES LOCATION(location_id)
);

CREATE TABLE TRANSFERLINE
(
  quantity INT NOT NULL CHECK (quantity > 0),
  transfer_id INT NOT NULL,
  lot_id INT NOT NULL,
  PRIMARY KEY (transfer_id, lot_id),
  FOREIGN KEY (transfer_id) REFERENCES TRANSFER(transfer_id),
  FOREIGN KEY (lot_id) REFERENCES LOT(lot_id)
);

CREATE TABLE PARLEVEL
(
  min_lvl INT NOT NULL CHECK (min_lvl >= 0),
  target_lvl INT NOT NULL,
  item_id INT NOT NULL,
  location_id INT NOT NULL,
  PRIMARY KEY (item_id, location_id),
  FOREIGN KEY (item_id) REFERENCES ITEM(item_id),
  FOREIGN KEY (location_id) REFERENCES LOCATION(location_id),
  CHECK (target_lvl >= min_lvl)
);


-- Indexes

-- Lots expiring soon: WHERE exp_date <= CURRENT_DATE + 30
CREATE INDEX idx_lot_exp_date ON LOT (exp_date);

-- An item's lots, oldest expiration first (stock levels, below-par, first-expiring-first-out)
CREATE INDEX idx_lot_item_exp ON LOT (item_id, exp_date);

-- Lots received on a purchase order
CREATE INDEX idx_lot_po ON LOT (po_id);

-- Where a lot is stored. The primary key (location_id, lot_id) only helps searches by location.
CREATE INDEX idx_inventory_lot ON INVENTORY (lot_id);

-- A location's transfer history over a date range (usage reports)
CREATE INDEX idx_transfer_location_time ON TRANSFER (location_id, transfer_time);

-- Usage of a lot. The primary key (transfer_id, lot_id) only helps searches by transfer.
CREATE INDEX idx_transferline_lot ON TRANSFERLINE (lot_id);

-- Purchase orders by supplier (on-time delivery per supplier)
CREATE INDEX idx_po_supplier ON PURCHASEORDER (supplier_id);

-- Order lines for an item. The primary key (po_id, item_id) only helps searches by order.
CREATE INDEX idx_poline_item ON PURCHASEORDERLINE (item_id);

-- Par levels for a location. The primary key (item_id, location_id) only helps searches by item.
CREATE INDEX idx_parlevel_location ON PARLEVEL (location_id);
