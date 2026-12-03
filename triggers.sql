-- Triggers. Run after schema.sql (and after sample.sql, so the sample rows are not logged):
--   1. Logins by anyone but an Administrator outside working hours are flagged.
--   2. Every time inventory is added or removed, the change is logged.
--
-- The program tells the database who is logged in by running, at login:
--   INSERT INTO login_log (staff_id) VALUES (<staff id>);
--   SELECT set_config('app.staff_id', '<staff id>', false);
-- The second line lets the inventory log record which staff member made each change.

DROP TABLE IF EXISTS LOGIN_LOG, INVENTORY_LOG CASCADE;
DROP FUNCTION IF EXISTS within_working_hours(TIMESTAMP) CASCADE;
DROP FUNCTION IF EXISTS check_login_hours() CASCADE;
DROP FUNCTION IF EXISTS log_inventory_change() CASCADE;
DROP SEQUENCE IF EXISTS InventoryUpdate;


-- ==================================================================
-- 1. LOGINS OUTSIDE WORKING HOURS
-- ==================================================================

-- One row per login. staff_id has no foreign key so that a staff member
-- can still be deleted without losing their login history.
CREATE TABLE LOGIN_LOG
(
  login_id    SERIAL PRIMARY KEY,
  staff_id    INT NOT NULL,
  login_time  TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
  after_hours BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_login_log_after_hours ON LOGIN_LOG (after_hours, login_time);

-- Working hours: Monday to Friday, 7:00 AM to 7:00 PM.
-- Change the hours here; the trigger uses only this function.
CREATE FUNCTION within_working_hours(t TIMESTAMP)
RETURNS BOOLEAN AS
$BODY$
BEGIN
  RETURN EXTRACT(ISODOW FROM t) BETWEEN 1 AND 5          -- 1 = Monday ... 5 = Friday
     AND t::TIME >= TIME '07:00'
     AND t::TIME <  TIME '19:00';
END;
$BODY$
LANGUAGE plpgsql IMMUTABLE;

-- Before a login is saved: flag it if it is outside working hours
-- and the staff member is not an Administrator.
CREATE FUNCTION check_login_hours()
RETURNS TRIGGER AS
$BODY$
DECLARE
  staff_name VARCHAR(100);
  role_name  VARCHAR(50);
BEGIN
  SELECT S.name, R.name INTO staff_name, role_name
  FROM staff S JOIN role R ON R.role_id = S.role_id
  WHERE S.staff_id = NEW.staff_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Login refused: no staff member with id %', NEW.staff_id;
  END IF;

  NEW.after_hours := role_name <> 'Administrator'
                     AND NOT within_working_hours(NEW.login_time);

  IF NEW.after_hours THEN
    RAISE WARNING 'After-hours login: % (%, staff id %) at %',
      staff_name, role_name, NEW.staff_id, to_char(NEW.login_time, 'Dy YYYY-MM-DD HH24:MI');
  END IF;

  RETURN NEW;
END;
$BODY$
LANGUAGE plpgsql;

CREATE TRIGGER login_hours_check
BEFORE INSERT ON LOGIN_LOG
FOR EACH ROW
EXECUTE PROCEDURE check_login_hours();


-- ==================================================================
-- 2. INVENTORY ADDED OR REMOVED
-- ==================================================================

-- One row per change to a quantity in INVENTORY.
-- staff_id is the logged-in staff member (NULL if the change came from outside
-- the program, e.g. psql); db_user is the database account either way.
CREATE TABLE INVENTORY_LOG
(
  log_id       SERIAL PRIMARY KEY,
  change_time  TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
  action       VARCHAR(10) NOT NULL CHECK (action IN ('added', 'removed')),
  location_id  INT NOT NULL,
  lot_id       INT NOT NULL,
  old_quantity INT NOT NULL,
  new_quantity INT NOT NULL,
  change       INT NOT NULL,         -- positive when added, negative when removed
  staff_id     INT,
  db_user      TEXT NOT NULL DEFAULT current_user
);

CREATE INDEX idx_inventory_log_lot ON INVENTORY_LOG (location_id, lot_id, change_time);

-- After a row of INVENTORY is inserted, updated or deleted: log how much was added or removed.
CREATE FUNCTION log_inventory_change()
RETURNS TRIGGER AS
$BODY$
DECLARE
  old_qty INT := 0;
  new_qty INT := 0;
  loc     INT;
  lot     INT;
BEGIN
  IF TG_OP IN ('UPDATE', 'DELETE') THEN
    old_qty := OLD.quantity;
    loc := OLD.location_id;
    lot := OLD.lot_id;
  END IF;
  IF TG_OP IN ('INSERT', 'UPDATE') THEN
    new_qty := NEW.quantity;
    loc := NEW.location_id;
    lot := NEW.lot_id;
  END IF;

  -- An update that leaves the quantity the same is not a change.
  IF new_qty <> old_qty THEN
    INSERT INTO INVENTORY_LOG (action, location_id, lot_id, old_quantity, new_quantity, change, staff_id)
    VALUES (CASE WHEN new_qty > old_qty THEN 'added' ELSE 'removed' END,
            loc, lot, old_qty, new_qty, new_qty - old_qty,
            NULLIF(current_setting('app.staff_id', true), '')::INT);
  END IF;

  RETURN NULL;   -- AFTER trigger: return value is ignored
END;
$BODY$
LANGUAGE plpgsql;

CREATE TRIGGER inventory_change_log
AFTER INSERT OR UPDATE OF quantity OR DELETE ON INVENTORY
FOR EACH ROW
EXECUTE PROCEDURE log_inventory_change();
