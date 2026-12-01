
DROP TABLE IF EXISTS
    SUPPLIER, ROLE, STAFF, PURCHASEORDER, CATEGORY, ITEM, PURCHASEORDERLINE,
    LOT, LOCATION, INVENTORY, TRANSFER, TRANSFERLINE, PARLEVEL
CASCADE;
CREATE TABLE SUPPLIER
(
  supplier_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  supplier_phone VARCHAR(20) NOT NULL UNIQUE,
  supplier_email VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE ROLE
(
  role_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE STAFF
(
  staff_id INT NOT NULL UNIQUE PRIMARY KEY,
  name VARCHAR(100) NOT NULL ,
  role_id INT NOT NULL,
  FOREIGN KEY (role_id) REFERENCES ROLE(role_id)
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
  CHECK (status <> 'received' OR received_date IS NOT NULL)
);

CREATE TABLE CATEGORY
(
  category_id INT NOT NULL UNIQUE PRIMARY KEY,
  category_name VARCHAR(50) NOT NULL UNIQUE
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
  FOREIGN KEY (supplier_id) REFERENCES SUPPLIER(supplier_id)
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
  FOREIGN KEY (po_id) REFERENCES PURCHASEORDER(po_id)
);


CREATE TABLE LOCATION (
  location_id   INT PRIMARY KEY,
  name          VARCHAR(100) NOT NULL UNIQUE,
  location_type VARCHAR(30) NOT NULL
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
