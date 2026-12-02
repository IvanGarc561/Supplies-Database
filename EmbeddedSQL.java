/*
 * Template JAVA User Interface
 * =============================
 *
 * Database Management Systems
 * Department of Computer Science &amp; Engineering
 * University of California - Riverside
 *
 * Target DBMS: 'Postgres'
 *
 */


import java.sql.DriverManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * This class defines a simple embedded SQL utility class that is designed to
 * work with PostgreSQL JDBC drivers.
 *
 * Editable data:
 *   - Inventory : receive new lots into a location, adjust / remove stock
 *   - Category  : add categories and add items into their categories
 *   - Staff     : add staff and change their role (privileges)
 * The remaining tables (purchase orders, transfers, ...) record transactions
 * and are only read here.
 */
public class EmbeddedSQL {

   // reference to physical database connection.
   private Connection _connection = null;

   // handling the keyboard inputs through a BufferedReader
   // This variable can be global for convenience.
   static BufferedReader in = new BufferedReader(
                                new InputStreamReader(System.in));

   /**
    * Creates a new instance of EmbeddedSQL
    *
    * @param dbname the name of the database
    * @param dbport the port PostgreSQL listens on
    * @param user the user name used to login to the database
    * @param passwd the user login password
    * @throws java.sql.SQLException when failed to make a connection.
    */
   public EmbeddedSQL (String dbname, String dbport, String user, String passwd) throws SQLException {

      System.out.print("Connecting to database...");
      try{
         // constructs the connection URL
         String url = "jdbc:postgresql://localhost:" + dbport + "/" + dbname;
         System.out.println ("Connection URL: " + url + "\n");

         // obtain a physical connection
         this._connection = DriverManager.getConnection(url, user, passwd);
         System.out.println("Done");
      }catch (Exception e){
         System.err.println("Error - Unable to Connect to Database: " + e.getMessage() );
         System.out.println("Make sure you started postgres on this machine");
         System.exit(-1);
      }//end catch
   }//end EmbeddedSQL

   /** Binds each parameter to its ? placeholder, in order. */
   private PreparedStatement prepare (String sql, Object... params) throws SQLException {
      PreparedStatement stmt = this._connection.prepareStatement(sql);
      for (int i = 0; i < params.length; i++)
         stmt.setObject(i + 1, params[i]);
      return stmt;
   }

   /**
    * Method to execute an update SQL statement (INSERT, UPDATE, DELETE, ...).
    * Values are passed as parameters for the ? placeholders in the SQL.
    *
    * @return the number of rows changed
    * @throws java.sql.SQLException when update failed
    */
   public int executeUpdate (String sql, Object... params) throws SQLException {
      try (PreparedStatement stmt = prepare(sql, params)) {
         return stmt.executeUpdate();
      }
   }//end executeUpdate

   /**
    * Method to execute a query (SELECT) and print the results to standard out.
    * Values are passed as parameters for the ? placeholders in the SQL.
    *
    * @return the number of rows returned
    * @throws java.sql.SQLException when failed to execute the query
    */
   public int executeQuery (String query, Object... params) throws SQLException {
      try (PreparedStatement stmt = prepare(query, params);
           ResultSet rs = stmt.executeQuery()) {
         ResultSetMetaData rsmd = rs.getMetaData ();
         int numCol = rsmd.getColumnCount ();
         int rowCount = 0;

         boolean outputHeader = true;
         while (rs.next()){
            if(outputHeader){
               for(int i = 1; i <= numCol; i++)
                  System.out.print(rsmd.getColumnName(i) + "\t");
               System.out.println();
               outputHeader = false;
            }
            for (int i=1; i<=numCol; ++i)
               System.out.print (rs.getString (i) + "\t");
            System.out.println ();
            ++rowCount;
         }//end while
         return rowCount;
      }
   }//end executeQuery

   /** Runs a query that returns a single number (COUNT, MAX, ...). */
   public int queryInt (String query, Object... params) throws SQLException {
      try (PreparedStatement stmt = prepare(query, params);
           ResultSet rs = stmt.executeQuery()) {
         return rs.next() ? rs.getInt(1) : 0;
      }
   }

   /** Next free id for a table (ids are not SERIAL in the schema). */
   public int nextId (String table, String idColumn) throws SQLException {
      // table and column names are constants from this file, never user input
      return queryInt("SELECT COALESCE(MAX(" + idColumn + "), 0) + 1 FROM " + table);
   }

   /**
    * Method to close the physical connection if it is open.
    */
   public void cleanup(){
      try{
         if (this._connection != null){
            this._connection.close ();
         }//end if
      }catch (SQLException e){
         // ignored.
      }//end try
   }//end cleanup

   /**
    * The main execution method
    *
    * @param args the command line arguments this inclues the <mysql|pgsql> <login file>
    */
   public static void main (String[] args) {
      if (args.length != 3) {
         System.err.println (
            "Usage: " +
            "java [-classpath <classpath>] " +
            EmbeddedSQL.class.getName () +
            " <dbname> <port> <user>");
         return;
      }//end if

      Greeting();
      EmbeddedSQL esql = null;
      try{
         // use postgres JDBC driver.
         Class.forName ("org.postgresql.Driver");
         // instantiate the EmbeddedSQL object and creates a physical
         // connection.
         String dbname = args[0];
         String dbport = args[1];
         String user = args[2];
         esql = new EmbeddedSQL (dbname, dbport, user, "");

         boolean keepon = true;
         while(keepon) {
            System.out.println("\nMAIN MENU");
            System.out.println("---------");
            System.out.println("0. Insert Records");
            System.out.println("1. Search and Retrieve Records");
            System.out.println("2. Update Records");
            System.out.println("3. Delete Records");
            System.out.println("4. COUNT, SUM, MAX, AVG, MIN QUERY");
            System.out.println("5. SUBQUERY");
            System.out.println("6. COMPLEX RELATIONSHIP OR CONDITION SUCH AS IDENTIFIYING ENTITIES");
            System.out.println("7. JOINING MULTIPLE QUERIES");
            System.out.println("8. ADDITIONAL QUERY");
            System.out.println("9. < EXIT");

            switch (readChoice()){
               case 0: InsertRecords(esql); break;
               case 1: SearchRecords(esql); break;
               case 2: UpdateRecords(esql); break;
               case 3: DeleteRecords(esql); break;
               case 4: case 5: case 6: case 7: case 8:
                  System.out.println("Not implemented yet."); break;
               case 9: keepon = false; break;
               default : System.out.println("Unrecognized choice!"); break;
            }//end switch
         }//end while
      }catch(Exception e) {
         System.err.println (e.getMessage ());
      }finally{
         // make sure to cleanup the created table and close the connection.
         try{
            if(esql != null) {
               System.out.print("Disconnecting from database...");
               esql.cleanup ();
               System.out.println("Done\n\nBye !");
            }//end if
         }catch (Exception e) {
            // ignored.
         }//end try
      }//end try
   }//end main

   public static void Greeting(){
      System.out.println(
         "\n\n*******************************************************\n" +
         "              User Interface      	               \n" +
         "*******************************************************\n");
   }//end Greeting

   /*
    * Reads the users choice given from the keyboard
    * @int
    **/
   public static int readChoice() {
      int input;
      // returns only if a correct value is given.
      do {
         System.out.print("Please make your choice: ");
         try { // read the integer, parse it and break.
            input = Integer.parseInt(in.readLine().trim());
            break;
         }catch (Exception e) {
            System.out.println("Your input is invalid!");
            continue;
         }//end try
      }while (true);
      return input;
   }//end readChoice

   // ------------------------------------------------------------------
   // Input helpers: keep asking until the value has the right type.
   // ------------------------------------------------------------------

   static String readText(String prompt) throws Exception {
      while (true) {
         System.out.print("\t" + prompt + ": ");
         String s = in.readLine();
         if (s != null && !s.trim().isEmpty()) return s.trim();
         System.out.println("\tValue cannot be empty.");
      }
   }

   static int readInt(String prompt) throws Exception {
      while (true) {
         try { return Integer.parseInt(readText(prompt)); }
         catch (NumberFormatException e) { System.out.println("\tPlease enter a whole number."); }
      }
   }

   static BigDecimal readMoney(String prompt) throws Exception {
      while (true) {
         try { return new BigDecimal(readText(prompt)); }
         catch (NumberFormatException e) { System.out.println("\tPlease enter a number like 0.25"); }
      }
   }

   static java.sql.Date readDate(String prompt) throws Exception {
      while (true) {
         try { return java.sql.Date.valueOf(readText(prompt + " (YYYY-MM-DD)")); }
         catch (IllegalArgumentException e) { System.out.println("\tPlease use the format YYYY-MM-DD."); }
      }
   }

   static boolean readYesNo(String prompt) throws Exception {
      while (true) {
         String s = readText(prompt + " (y/n)").toLowerCase();
         if (s.equals("y") || s.equals("yes")) return true;
         if (s.equals("n") || s.equals("no"))  return false;
      }
   }

   /** Turns common constraint errors into a readable message. */
   static void printError(Exception e) {
      if (e instanceof SQLException) {
         String state = ((SQLException) e).getSQLState();
         if ("23503".equals(state)) {
            System.out.println("\tRefused: this record is linked to another record " +
               "(an id does not exist, or other rows still reference it).");
         } else if ("23505".equals(state)) {
            System.out.println("\tRefused: a record with that value already exists.");
         } else if ("23514".equals(state)) {
            System.out.println("\tRefused: a value breaks a rule of the database (check constraint).");
         }
      }
      System.err.println("\t" + e.getMessage());
   }

   static void printCount(int rows) {
      System.out.println("total row(s): " + rows);
   }

   // Lookup lists shown before the user picks an id.
   static void showLocations(EmbeddedSQL esql) throws SQLException {
      esql.executeQuery("SELECT location_id, name, location_type FROM location ORDER BY location_id");
   }
   static void showCategories(EmbeddedSQL esql) throws SQLException {
      esql.executeQuery("SELECT category_id, category_name FROM category ORDER BY category_id");
   }
   static void showSuppliers(EmbeddedSQL esql) throws SQLException {
      esql.executeQuery("SELECT supplier_id, name FROM supplier ORDER BY supplier_id");
   }
   static void showRoles(EmbeddedSQL esql) throws SQLException {
      esql.executeQuery("SELECT role_id, name FROM role ORDER BY role_id");
   }

   /** Sub-menu shared by insert / search / update / delete. */
   static int readArea(String action) {
      System.out.println("\n" + action);
      System.out.println("  1. Inventory (lots)");
      System.out.println("  2. Categories and Items");
      System.out.println("  3. Staff");
      System.out.println("  0. < Back");
      return readChoice();
   }

   // ==================================================================
   // 0. INSERT RECORDS
   // ==================================================================
   public static void InsertRecords(EmbeddedSQL esql){
      switch (readArea("INSERT RECORDS")) {
         case 1: InsertInventory(esql); break;
         case 2: InsertCategoryItem(esql); break;
         case 3: InsertStaff(esql); break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   static void InsertInventory(EmbeddedSQL esql){
      System.out.println("\n  1. Receive a new lot into a location");
      System.out.println("  2. Stock an existing lot in another location");
      int choice = readChoice();
      try{
         if (choice == 1) {
            // A lot must come from an item ordered on a purchase order.
            System.out.println("\nOrdered items not fully received yet (po_id, item_id):");
            esql.executeQuery(
               "SELECT pol.po_id, po.status, pol.item_id, i.name AS item, pol.quantity_ordered " +
               "FROM purchaseorderline pol " +
               "JOIN purchaseorder po ON po.po_id = pol.po_id " +
               "JOIN item i ON i.item_id = pol.item_id " +
               "WHERE po.status <> 'cancelled' " +
               "ORDER BY pol.po_id, pol.item_id");
            int poId   = readInt("Purchase order id");
            int itemId = readInt("Item id");
            String lotNumber = readText("Lot number");
            java.sql.Date exp = readDate("Expiration date");
            int qty = readInt("Quantity received");
            BigDecimal cost = readMoney("Unit cost");
            showLocations(esql);
            int locId = readInt("Location id to store it in");

            // Lot and its inventory row are saved together or not at all.
            esql._connection.setAutoCommit(false);
            try {
               int lotId = esql.nextId("lot", "lot_id");
               esql.executeUpdate(
                  "INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id) " +
                  "VALUES (?, ?, ?, ?, ?, ?, ?)",
                  lotId, lotNumber, exp, qty, cost, itemId, poId);
               esql.executeUpdate(
                  "INSERT INTO inventory (location_id, lot_id, quantity) VALUES (?, ?, ?)",
                  locId, lotId, qty);
               esql._connection.commit();
               System.out.println("\tLot " + lotId + " added with " + qty + " units at location " + locId + ".");
            } catch (Exception e) {
               esql._connection.rollback();
               throw e;
            } finally {
               esql._connection.setAutoCommit(true);
            }
         } else if (choice == 2) {
            esql.executeQuery(
               "SELECT lt.lot_id, lt.lot_number, i.name AS item, lt.exp_date " +
               "FROM lot lt JOIN item i ON i.item_id = lt.item_id ORDER BY lt.lot_id");
            int lotId = readInt("Lot id");
            showLocations(esql);
            int locId = readInt("Location id");
            int qty = readInt("Quantity");
            esql.executeUpdate(
               "INSERT INTO inventory (location_id, lot_id, quantity) VALUES (?, ?, ?)",
               locId, lotId, qty);
            System.out.println("\tInventory record added.");
         } else {
            System.out.println("Unrecognized choice!");
         }
      }catch(Exception e){
         printError(e);
      }
   }

   static void InsertCategoryItem(EmbeddedSQL esql){
      System.out.println("\n  1. Add a new category");
      System.out.println("  2. Add a new item into a category");
      int choice = readChoice();
      try{
         if (choice == 1) {
            String name = readText("Category name");
            int id = esql.nextId("category", "category_id");
            esql.executeUpdate(
               "INSERT INTO category (category_id, category_name) VALUES (?, ?)", id, name);
            System.out.println("\tCategory " + id + " '" + name + "' added.");
         } else if (choice == 2) {
            String name = readText("Item name");
            String unit = readText("Unit (e.g. each, box)");
            boolean perishable = readYesNo("Is it perishable?");
            BigDecimal cost = readMoney("Unit cost");
            String desc = readText("Description");
            showCategories(esql);
            int catId = readInt("Category id");
            showSuppliers(esql);
            int supId = readInt("Supplier id");
            int id = esql.nextId("item", "item_id");
            esql.executeUpdate(
               "INSERT INTO item (item_id, name, unit, is_perishable, unit_cost, description, category_id, supplier_id) " +
               "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
               id, name, unit, perishable, cost, desc, catId, supId);
            System.out.println("\tItem " + id + " '" + name + "' added.");
         } else {
            System.out.println("Unrecognized choice!");
         }
      }catch(Exception e){
         printError(e);
      }
   }

   static void InsertStaff(EmbeddedSQL esql){
      try{
         String name = readText("Staff name");
         showRoles(esql);
         int roleId = readInt("Role id");
         int id = esql.nextId("staff", "staff_id");
         esql.executeUpdate(
            "INSERT INTO staff (staff_id, name, role_id) VALUES (?, ?, ?)", id, name, roleId);
         System.out.println("\tStaff " + id + " '" + name + "' added.");
      }catch(Exception e){
         printError(e);
      }
   }

   // ==================================================================
   // 1. SEARCH AND RETRIEVE RECORDS
   // ==================================================================
   public static void SearchRecords(EmbeddedSQL esql){
      switch (readArea("SEARCH AND RETRIEVE RECORDS")) {
         case 1: SearchInventory(esql); break;
         case 2: SearchItems(esql); break;
         case 3: SearchStaff(esql); break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   // columns shown for every inventory search
   static final String INVENTORY_SELECT =
      "SELECT loc.name AS location, i.name AS item, lt.lot_id, lt.lot_number, " +
      "       lt.exp_date, inv.quantity " +
      "FROM inventory inv " +
      "JOIN location loc ON loc.location_id = inv.location_id " +
      "JOIN lot lt       ON lt.lot_id = inv.lot_id " +
      "JOIN item i       ON i.item_id = lt.item_id ";

   static void SearchInventory(EmbeddedSQL esql){
      System.out.println("\n  1. By item name");
      System.out.println("  2. By location");
      System.out.println("  3. Lots expiring within N days");
      int choice = readChoice();
      try{
         int rows;
         if (choice == 1) {
            String name = readText("Item name (part of it is fine)");
            rows = esql.executeQuery(INVENTORY_SELECT +
               "WHERE i.name ILIKE ? ORDER BY i.name, lt.exp_date", "%" + name + "%");
         } else if (choice == 2) {
            showLocations(esql);
            int locId = readInt("Location id");
            rows = esql.executeQuery(INVENTORY_SELECT +
               "WHERE inv.location_id = ? ORDER BY i.name, lt.exp_date", locId);
         } else if (choice == 3) {
            int days = readInt("Number of days");
            rows = esql.executeQuery(INVENTORY_SELECT +
               "WHERE lt.exp_date <= CURRENT_DATE + ? AND inv.quantity > 0 " +
               "ORDER BY lt.exp_date", days);
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   static void SearchItems(EmbeddedSQL esql){
      System.out.println("\n  1. Items in a category");
      System.out.println("  2. Items by name");
      System.out.println("  3. List all categories");
      int choice = readChoice();
      String itemSelect =
         "SELECT i.item_id, i.name, c.category_name, i.unit, i.unit_cost, " +
         "       i.is_perishable, s.name AS supplier, i.description " +
         "FROM item i " +
         "JOIN category c ON c.category_id = i.category_id " +
         "JOIN supplier s ON s.supplier_id = i.supplier_id ";
      try{
         int rows;
         if (choice == 1) {
            showCategories(esql);
            int catId = readInt("Category id");
            rows = esql.executeQuery(itemSelect + "WHERE i.category_id = ? ORDER BY i.name", catId);
         } else if (choice == 2) {
            String name = readText("Item name (part of it is fine)");
            rows = esql.executeQuery(itemSelect + "WHERE i.name ILIKE ? ORDER BY i.name", "%" + name + "%");
         } else if (choice == 3) {
            rows = esql.executeQuery(
               "SELECT c.category_id, c.category_name, COUNT(i.item_id) AS num_items " +
               "FROM category c LEFT JOIN item i ON i.category_id = c.category_id " +
               "GROUP BY c.category_id, c.category_name ORDER BY c.category_id");
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   static void SearchStaff(EmbeddedSQL esql){
      System.out.println("\n  1. Staff by name");
      System.out.println("  2. Staff by role");
      System.out.println("  3. List all staff");
      int choice = readChoice();
      String staffSelect =
         "SELECT s.staff_id, s.name, r.name AS role " +
         "FROM staff s JOIN role r ON r.role_id = s.role_id ";
      try{
         int rows;
         if (choice == 1) {
            String name = readText("Name (part of it is fine)");
            rows = esql.executeQuery(staffSelect + "WHERE s.name ILIKE ? ORDER BY s.name", "%" + name + "%");
         } else if (choice == 2) {
            showRoles(esql);
            int roleId = readInt("Role id");
            rows = esql.executeQuery(staffSelect + "WHERE s.role_id = ? ORDER BY s.name", roleId);
         } else if (choice == 3) {
            rows = esql.executeQuery(staffSelect + "ORDER BY s.staff_id");
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   // ==================================================================
   // 2. UPDATE RECORDS
   // ==================================================================
   public static void UpdateRecords(EmbeddedSQL esql){
      switch (readArea("UPDATE RECORDS")) {
         case 1: UpdateInventory(esql); break;
         case 2: UpdateItem(esql); break;
         case 3: UpdateStaff(esql); break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   static void UpdateInventory(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id");
         int rows = esql.executeQuery(INVENTORY_SELECT +
            "WHERE inv.location_id = ? ORDER BY lt.lot_id", locId);
         if (rows == 0) { System.out.println("\tNo inventory at that location."); return; }
         int lotId = readInt("Lot id");
         int qty = readInt("New quantity");
         int changed = esql.executeUpdate(
            "UPDATE inventory SET quantity = ? WHERE location_id = ? AND lot_id = ?",
            qty, locId, lotId);
         System.out.println(changed == 0 ? "\tNo matching inventory record."
                                         : "\tQuantity updated.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void UpdateItem(EmbeddedSQL esql){
      System.out.println("\n  1. Move an item to another category");
      System.out.println("  2. Change an item's unit cost");
      System.out.println("  3. Rename a category");
      int choice = readChoice();
      try{
         int changed;
         if (choice == 1 || choice == 2) {
            String name = readText("Item name (part of it is fine)");
            esql.executeQuery(
               "SELECT i.item_id, i.name, c.category_name, i.unit_cost FROM item i " +
               "JOIN category c ON c.category_id = i.category_id " +
               "WHERE i.name ILIKE ? ORDER BY i.item_id", "%" + name + "%");
            int itemId = readInt("Item id");
            if (choice == 1) {
               showCategories(esql);
               int catId = readInt("New category id");
               changed = esql.executeUpdate(
                  "UPDATE item SET category_id = ? WHERE item_id = ?", catId, itemId);
            } else {
               BigDecimal cost = readMoney("New unit cost");
               changed = esql.executeUpdate(
                  "UPDATE item SET unit_cost = ? WHERE item_id = ?", cost, itemId);
            }
         } else if (choice == 3) {
            showCategories(esql);
            int catId = readInt("Category id");
            String name = readText("New category name");
            changed = esql.executeUpdate(
               "UPDATE category SET category_name = ? WHERE category_id = ?", name, catId);
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         System.out.println(changed == 0 ? "\tNo matching record." : "\tRecord updated.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void UpdateStaff(EmbeddedSQL esql){
      try{
         esql.executeQuery(
            "SELECT s.staff_id, s.name, r.name AS role FROM staff s " +
            "JOIN role r ON r.role_id = s.role_id ORDER BY s.staff_id");
         int staffId = readInt("Staff id");
         showRoles(esql);
         int roleId = readInt("New role id");
         int changed = esql.executeUpdate(
            "UPDATE staff SET role_id = ? WHERE staff_id = ?", roleId, staffId);
         System.out.println(changed == 0 ? "\tNo staff with that id." : "\tRole (privileges) updated.");
      }catch(Exception e){
         printError(e);
      }
   }

   // ==================================================================
   // 3. DELETE RECORDS
   // ==================================================================
   public static void DeleteRecords(EmbeddedSQL esql){
      switch (readArea("DELETE RECORDS")) {
         case 1: DeleteInventory(esql); break;
         case 2: DeleteCategoryItem(esql); break;
         case 3: DeleteStaff(esql); break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   static void DeleteInventory(EmbeddedSQL esql){
      try{
         // Removes a lot from a location's shelf (e.g. expired or used up).
         // The LOT row itself stays, because purchase orders and transfers refer to it.
         showLocations(esql);
         int locId = readInt("Location id");
         int rows = esql.executeQuery(INVENTORY_SELECT +
            "WHERE inv.location_id = ? ORDER BY lt.lot_id", locId);
         if (rows == 0) { System.out.println("\tNo inventory at that location."); return; }
         int lotId = readInt("Lot id to remove from this location");
         if (!readYesNo("Remove lot " + lotId + " from location " + locId + "?")) return;
         int changed = esql.executeUpdate(
            "DELETE FROM inventory WHERE location_id = ? AND lot_id = ?", locId, lotId);
         System.out.println(changed == 0 ? "\tNo matching inventory record." : "\tInventory record deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void DeleteCategoryItem(EmbeddedSQL esql){
      System.out.println("\n  1. Delete an item");
      System.out.println("  2. Delete an empty category");
      int choice = readChoice();
      try{
         int changed;
         if (choice == 1) {
            // Only works for items never ordered / stocked; the database refuses otherwise.
            String name = readText("Item name (part of it is fine)");
            esql.executeQuery(
               "SELECT item_id, name FROM item WHERE name ILIKE ? ORDER BY item_id", "%" + name + "%");
            int itemId = readInt("Item id");
            if (!readYesNo("Delete item " + itemId + "?")) return;
            changed = esql.executeUpdate("DELETE FROM item WHERE item_id = ?", itemId);
         } else if (choice == 2) {
            showCategories(esql);
            int catId = readInt("Category id");
            if (!readYesNo("Delete category " + catId + "?")) return;
            changed = esql.executeUpdate("DELETE FROM category WHERE category_id = ?", catId);
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         System.out.println(changed == 0 ? "\tNo matching record." : "\tRecord deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void DeleteStaff(EmbeddedSQL esql){
      try{
         // Staff who placed orders or made transfers cannot be deleted, so their history stays.
         esql.executeQuery(
            "SELECT s.staff_id, s.name, r.name AS role FROM staff s " +
            "JOIN role r ON r.role_id = s.role_id ORDER BY s.staff_id");
         int staffId = readInt("Staff id");
         if (!readYesNo("Delete staff " + staffId + "?")) return;
         int changed = esql.executeUpdate("DELETE FROM staff WHERE staff_id = ?", staffId);
         System.out.println(changed == 0 ? "\tNo staff with that id." : "\tStaff deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

}//end EmbeddedSQL
