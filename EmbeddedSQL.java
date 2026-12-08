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
import java.util.ArrayList;
import java.util.List;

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

   // The staff member using the program, set by Login().
   private int    currentStaffId;
   private String currentStaffName;
   private String currentRole;

   // Role names from the ROLE table.
   static final String ROLE_STUDENT = "Student Assistant";
   static final String ROLE_MEDICAL_STAFF = "Medical Staff";
   static final String ROLE_ADMIN   = "Administrator";

   boolean isAdmin()   { return ROLE_ADMIN.equalsIgnoreCase(currentRole); }
   boolean isStudent() { return ROLE_STUDENT.equalsIgnoreCase(currentRole); }
   boolean isMedicalStaff() {return ROLE_MEDICAL_STAFF.equalsIgnoreCase(currentRole); }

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
    * Method to execute a query (SELECT) and print the results to standard out
    * as an aligned table. Values are passed as parameters for the ? placeholders.
    *
    * @return the number of rows returned
    * @throws java.sql.SQLException when failed to execute the query
    */
   public int executeQuery (String query, Object... params) throws SQLException {
      try (PreparedStatement stmt = prepare(query, params);
           ResultSet rs = stmt.executeQuery()) {
         ResultSetMetaData rsmd = rs.getMetaData ();
         int numCol = rsmd.getColumnCount ();

         // Read every row first so each column can be padded to its widest value.
         List<String[]> rows = new ArrayList<>();
         int[] width = new int[numCol];
         String[] header = new String[numCol];
         for (int i = 0; i < numCol; i++) {
            header[i] = rsmd.getColumnLabel(i + 1);
            width[i] = header[i].length();
         }
         while (rs.next()) {
            String[] row = new String[numCol];
            for (int i = 0; i < numCol; i++) {
               String v = rs.getString(i + 1);
               row[i] = (v == null) ? "-" : v;
               width[i] = Math.max(width[i], row[i].length());
            }
            rows.add(row);
         }
         if (rows.isEmpty()) {
            System.out.println("\t(no results)");
            return 0;
         }

         StringBuilder line = new StringBuilder();
         for (int i = 0; i < numCol; i++) {
            if (i > 0) line.append("-+-");
            for (int k = 0; k < width[i]; k++) line.append('-');
         }
         System.out.println(formatRow(header, width));
         System.out.println(line);
         for (String[] row : rows)
            System.out.println(formatRow(row, width));
         return rows.size();
      }
   }//end executeQuery

   private static String formatRow (String[] cells, int[] width) {
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < cells.length; i++) {
         if (i > 0) sb.append(" | ");
         sb.append(String.format("%-" + width[i] + "s", cells[i]));
      }
      return sb.toString();
   }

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
         Login(esql);

         // Permissions:
         //   Student Assistant : insert / delete inventory, search, reports, restock, remove
         //   Medical Staff     : search, reports, restock, remove
         //   Administrator     : everything (only role that can update records)
         boolean keepon = true;
         while(keepon) {
            boolean student = esql.isStudent();
            boolean admin   = esql.isAdmin();
            boolean medicalstaff = esql.isMedicalStaff();
            System.out.println("\nMAIN MENU   (logged in as " + esql.currentStaffName +
                               " - " + esql.currentRole + ")");
            System.out.println("---------"); 
            System.out.println("RECORDS");
            if (student || admin) System.out.println("0. Insert Records");
            System.out.println("1. Search and Retrieve Records");
            if (admin) System.out.println("2. Update Records");
            if (student || admin) System.out.println("3. Delete Records");
            System.out.println("REPORTS");
            System.out.println("4. Inventory summary by location");
            System.out.println("5. Items below par level (need restocking)");
            System.out.println("6. Reliable suppliers / fully stocked locations");
            System.out.println("7. Supply usage history");
            System.out.println("8. Most / least used items ranking");
            System.out.println("9. Expired and expiring stock");
            System.out.println("SUPPLY ACTIONS");
            System.out.println("10. Restock a cabinet from Central Pharmacy");
            System.out.println("11. Remove items (use, expired, damaged)");
            if (admin) System.out.println("12. Place a purchase order");
            System.out.println("13. Log in as a different staff member");
            System.out.println("14. < EXIT");

            int choice = readChoice();
            // Options hidden from the menu are also refused if typed in.
            if (choice == 0 && !(student || admin)) {
               denied("only Administrators and Student Assistants can insert records");
               continue;
            }
            if (choice == 2 && !admin) {
               denied("only Administrators can update records");
               continue;
            }
            if (choice == 3 && !(student || admin)) {
               denied("only Administrators and Student Assistants can delete records");
               continue;
            }
            switch (choice){
               case 0: InsertRecords(esql); break;
               case 1: SearchRecords(esql); break;
               case 2: UpdateRecords(esql); break;
               case 3: DeleteRecords(esql); break;
               case 4: InventorySummaryReport(esql); break;
               case 5: BelowParReport(esql); break;
               case 6: ForAllReport(esql); break;
               case 7: UsageHistoryReport(esql); break;
               case 8: ItemUsageRanking(esql); break;
               case 9: ExpiringStockReport(esql); break;
               case 10: Restock(esql); break;
               case 11: RemoveItems(esql); break;
               case 12:
                  if (admin) PlaceOrder(esql);
                  else denied("only Administrators can place purchase orders");
                  break;
               case 13: Login(esql); break;
               case 14: keepon = false; break;
               default : System.out.println("Unrecognized choice!"); break;
            }//end switch
         }//end while
      }catch(Exception e) {
         System.err.println (e.getMessage ());
      }finally{
         // make sure to cleanup the created table and close the connection
         try{
            if(esql != null) {
               System.out.print("Disconnecting from database...");
               esql.cleanup ();
               System.out.println("Done\n\nBye !");
            }//end if
         }catch (Exception e) {
            // ignored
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
   // Input helpers: keep asking until the value has the right type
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
            System.out.println("\tRefused: a value breaks a rule of the database. Please check restraints!");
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
         case 1: if(esql.isStudent() || esql.isAdmin()) InsertInventory(esql);
         else denied("Only Students or Admin can manage inventory");
          break;
         case 2: if (esql.isAdmin()) InsertCategoryItem(esql); 
            else denied("only Administrators can manage items");
            break;
         case 3:
            if (esql.isAdmin()) InsertStaff(esql);
            else denied("only Administrators can manage staff");
            break;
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
         case 1:
            if (esql.isAdmin()) UpdateInventory(esql);
            else denied("only Administrators can update inventory");
            break;
         case 2: 
            if (esql.isAdmin()) UpdateItem(esql);
            else denied("only Administrators can manage items");
             break;
         case 3:
            if (esql.isAdmin()) UpdateStaff(esql);
            else denied("only Administrators can manage staff");
            break;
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
         case 1:
            if (esql.isStudent() || esql.isAdmin()) DeleteInventory(esql);
            else denied("only Administrators and Student Assistants can delete inventory");
            break;
         case 2:
            if (esql.isAdmin()) DeleteCategoryItem(esql);
            else denied("only Administrators can delete items and categories");
            break;
         case 3:
            if (esql.isAdmin()) DeleteStaff(esql);
            else denied("only Administrators can manage staff");
            break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   static void DeleteInventory(EmbeddedSQL esql){
      try{
         // Removes a lot from a location's shelf expired or used up.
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

   // ==================================================================
   // REPORTS (menu 4 - 9)
   // ==================================================================

   // Unexpired units of par item p.item_id at par location p.location_id.
   // Correlated subquery: it is re-evaluated for each PARLEVEL row p.
   static final String ON_HAND_SUBQUERY =
      "(SELECT COALESCE(SUM(inv.quantity), 0) " +
      "   FROM inventory inv JOIN lot lt ON lt.lot_id = inv.lot_id " +
      "  WHERE inv.location_id = p.location_id " +
      "    AND lt.item_id = p.item_id " +
      "    AND lt.exp_date >= CURRENT_DATE)";

   /**
    * 4. AGGREGATE (COUNT, SUM, MIN with GROUP BY):
    * How much stock does each location hold, what is it worth,
    * and when does its next lot expire?
    */
   public static void InventorySummaryReport(EmbeddedSQL esql){
      System.out.println("\nINVENTORY SUMMARY BY LOCATION (highest value first)");
      try{
         int rows = esql.executeQuery(
            "SELECT loc.name AS location, loc.location_type AS type, " +
            "       COUNT(DISTINCT lt.item_id) FILTER (WHERE inv.quantity > 0) AS items_in_stock, " +
            "       COALESCE(SUM(inv.quantity), 0) AS total_units, " +
            "       COALESCE(SUM(inv.quantity * lt.unit_cost), 0)::NUMERIC(12,2) AS stock_value, " +
            "       MIN(lt.exp_date) FILTER (WHERE inv.quantity > 0) AS next_expiration " +
            "FROM location loc " +
            "LEFT JOIN inventory inv ON inv.location_id = loc.location_id " +
            "LEFT JOIN lot lt        ON lt.lot_id = inv.lot_id " +
            "GROUP BY loc.location_id, loc.name, loc.location_type " +
            "ORDER BY stock_value DESC, loc.name");
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /**
    * 5. CORRELATED SUBQUERY:
    * Which items at which locations have fewer unexpired units than their
    * par minimum, and how many units bring them back up to target?
    */
   public static void BelowParReport(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id (0 = all locations)");
         System.out.println("\nITEMS BELOW PAR LEVEL (expired units are not counted)");
         int rows = esql.executeQuery(
            "SELECT location, item, on_hand, min_lvl, target_lvl, " +
            "       target_lvl - on_hand AS units_to_restock " +
            "FROM (SELECT p.location_id, loc.name AS location, i.name AS item, " +
            "             p.min_lvl, p.target_lvl, " + ON_HAND_SUBQUERY + " AS on_hand " +
            "        FROM parlevel p " +
            "        JOIN location loc ON loc.location_id = p.location_id " +
            "        JOIN item i       ON i.item_id = p.item_id) par " +
            "WHERE on_hand < min_lvl AND (? = 0 OR location_id = ?) " +
            "ORDER BY location, units_to_restock DESC",
            locId, locId);
         if (rows == 0) System.out.println("\tEverything is at or above its par minimum.");
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /**
    * 6. CONDITION ACROSS ALL RELATED RECORDS (NOT EXISTS):
    *  1) Suppliers whose EVERY received purchase order arrived on or before
    *     its expected date.
    *  2) Locations where EVERY par-level item is at or above its minimum.
    */
   public static void ForAllReport(EmbeddedSQL esql){
      System.out.println("\n  1. Suppliers that delivered every order on time");
      System.out.println("  2. Locations with every par item fully stocked");
      int choice = readChoice();
      try{
         int rows;
         if (choice == 1) {
            System.out.println("\nSUPPLIERS WITH NO LATE DELIVERIES");
            rows = esql.executeQuery(
               "SELECT s.name AS supplier, s.supplier_phone AS phone, s.supplier_email AS email, " +
               "       (SELECT COUNT(*) FROM purchaseorder po " +
               "         WHERE po.supplier_id = s.supplier_id AND po.status = 'received') AS orders_received " +
               "FROM supplier s " +
               // has delivered at least once ...
               "WHERE EXISTS (SELECT 1 FROM purchaseorder po " +
               "               WHERE po.supplier_id = s.supplier_id AND po.status = 'received') " +
               // ... and no delivery was late
               "  AND NOT EXISTS (SELECT 1 FROM purchaseorder po " +
               "                   WHERE po.supplier_id = s.supplier_id AND po.status = 'received' " +
               "                     AND po.received_date > po.expected_date) " +
               "ORDER BY orders_received DESC, s.name");
         } else if (choice == 2) {
            System.out.println("\nLOCATIONS WITH EVERY PAR ITEM AT OR ABOVE MINIMUM");
            rows = esql.executeQuery(
               "SELECT loc.name AS location, loc.location_type AS type, COUNT(*) AS par_items " +
               "FROM location loc JOIN parlevel par ON par.location_id = loc.location_id " +
               "WHERE NOT EXISTS (SELECT 1 FROM parlevel p " +
               "                   WHERE p.location_id = loc.location_id " +
               "                     AND " + ON_HAND_SUBQUERY + " < p.min_lvl) " +
               "GROUP BY loc.location_id, loc.name, loc.location_type " +
               "ORDER BY loc.name");
         } else {
            System.out.println("Unrecognized choice!");
            return;
         }
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /**
    * 7. MULTI-TABLE JOIN (8 relations):
    * Who restocked or removed what, from where, and when, over the last N days.
    */
   public static void UsageHistoryReport(EmbeddedSQL esql){
      try{
         int days = readInt("Show the last how many days");
         showLocations(esql);
         int locId = readInt("Location id (0 = all locations)");
         System.out.println("\nSUPPLY USAGE HISTORY (newest first)");
         int rows = esql.executeQuery(
            "SELECT to_char(t.transfer_time, 'YYYY-MM-DD HH24:MI') AS time, " +
            "       t.transfer_type AS type, loc.name AS location, i.name AS item, " +
            "       c.category_name AS category, lt.lot_number AS lot, tl.quantity, " +
            "       st.name AS staff, r.name AS role " +
            "FROM transfer t " +
            "JOIN transferline tl ON tl.transfer_id = t.transfer_id " +
            "JOIN lot lt          ON lt.lot_id = tl.lot_id " +
            "JOIN item i          ON i.item_id = lt.item_id " +
            "JOIN category c      ON c.category_id = i.category_id " +
            "JOIN location loc    ON loc.location_id = t.location_id " +
            "JOIN staff st        ON st.staff_id = t.staff_id " +
            "JOIN role r          ON r.role_id = st.role_id " +
            "WHERE t.transfer_time >= CURRENT_DATE - ? " +
            "  AND (? = 0 OR t.location_id = ?) " +
            "ORDER BY t.transfer_time DESC, i.name",
            days, locId, locId);
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /**
    * 8. RANKING (RANK() window function + ORDER BY + LIMIT):
    * The N most (or least) used items over the last N days, by units removed.
    */
   public static void ItemUsageRanking(EmbeddedSQL esql){
      System.out.println("\n  1. Most used items");
      System.out.println("  2. Least used items (of those used at all)");
      int choice = readChoice();
      if (choice != 1 && choice != 2) { System.out.println("Unrecognized choice!"); return; }
      // Only one of these two constants is pasted into the SQL, never user text.
      String direction = (choice == 1) ? "DESC" : "ASC";
      try{
         int days = readInt("Over the last how many days");
         int topN = readInt("How many items to show");
         System.out.println("\n" + (choice == 1 ? "MOST" : "LEAST") + " USED ITEMS, LAST " + days + " DAYS");
         int rows = esql.executeQuery(
            "SELECT RANK() OVER (ORDER BY SUM(tl.quantity) " + direction + ") AS rank, " +
            "       i.name AS item, c.category_name AS category, " +
            "       SUM(tl.quantity) AS units_removed, " +
            "       COUNT(DISTINCT t.transfer_id) AS times_removed, " +
            "       SUM(tl.quantity * lt.unit_cost)::NUMERIC(12,2) AS cost " +
            "FROM transfer t " +
            "JOIN transferline tl ON tl.transfer_id = t.transfer_id " +
            "JOIN lot lt          ON lt.lot_id = tl.lot_id " +
            "JOIN item i          ON i.item_id = lt.item_id " +
            "JOIN category c      ON c.category_id = i.category_id " +
            "WHERE t.transfer_type = 'remove' AND t.transfer_time >= CURRENT_DATE - ? " +
            "GROUP BY i.item_id, i.name, c.category_name " +
            "ORDER BY rank, i.name " +
            "LIMIT ?",
            days, topN);
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /**
    * 9. ADDITIONAL REPORT:
    * Stock still on shelves that has expired or expires within N days,
    * with its dollar value, so it can be used first or pulled.
    */
   public static void ExpiringStockReport(EmbeddedSQL esql){
      try{
         int days = readInt("Include lots expiring within how many days");
         System.out.println("\nEXPIRED AND EXPIRING STOCK (soonest first)");
         int rows = esql.executeQuery(
            "SELECT loc.name AS location, i.name AS item, lt.lot_number AS lot, lt.exp_date, " +
            "       CASE WHEN lt.exp_date < CURRENT_DATE THEN 'EXPIRED' " +
            "            ELSE 'in ' || (lt.exp_date - CURRENT_DATE) || ' days' END AS status, " +
            "       inv.quantity, (inv.quantity * lt.unit_cost)::NUMERIC(12,2) AS value_at_risk " +
            "FROM inventory inv " +
            "JOIN lot lt       ON lt.lot_id = inv.lot_id " +
            "JOIN item i       ON i.item_id = lt.item_id " +
            "JOIN location loc ON loc.location_id = inv.location_id " +
            "WHERE inv.quantity > 0 AND lt.exp_date <= CURRENT_DATE + ? " +
            "ORDER BY lt.exp_date, loc.name",
            days);
         printCount(rows);
         if (rows > 0) {
            esql.executeQuery(
               "SELECT COUNT(DISTINCT lt.lot_id) AS lots, SUM(inv.quantity) AS units, " +
               "       SUM(inv.quantity * lt.unit_cost)::NUMERIC(12,2) AS total_value_at_risk " +
               "FROM inventory inv JOIN lot lt ON lt.lot_id = inv.lot_id " +
               "WHERE inv.quantity > 0 AND lt.exp_date <= CURRENT_DATE + ?",
               days);
         }
      }catch(Exception e){
         printError(e);
      }
   }

   // ==================================================================
   // LOGIN AND PERMISSIONS
   // ==================================================================

   /** Asks who is using the program and remembers their role. */
   public static void Login(EmbeddedSQL esql) throws Exception {
      System.out.println("\nLOG IN");
      esql.executeQuery(
         "SELECT s.staff_id, s.name, r.name AS role FROM staff s " +
         "JOIN role r ON r.role_id = s.role_id ORDER BY s.staff_id");
      while (true) {
         int staffId = readInt("Your staff id");
         try (PreparedStatement stmt = esql.prepare(
                 "SELECT s.name, r.name FROM staff s JOIN role r ON r.role_id = s.role_id " +
                 "WHERE s.staff_id = ?", staffId);
              ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
               esql.currentStaffId   = staffId;
               esql.currentStaffName = rs.getString(1);
               esql.currentRole      = rs.getString(2);
               System.out.println("\tWelcome, " + esql.currentStaffName + " (" + esql.currentRole + ").");
               esql.recordLogin();
               return;
            }
         }
         System.out.println("\tNo staff member with that id.");
      }
   }

   /**
    * Saves the login in LOGIN_LOG (a trigger flags it if it is outside working hours)
    * and tells the database who is logged in, so INVENTORY_LOG can record who made each change.
    */
   void recordLogin() throws SQLException {
      queryInt("SELECT 0 FROM set_config('app.staff_id', ?, false)", String.valueOf(currentStaffId));
      int afterHours = queryInt(
         "INSERT INTO login_log (staff_id) VALUES (?) RETURNING CASE WHEN after_hours THEN 1 ELSE 0 END",
         currentStaffId);
      if (afterHours == 1)
         System.out.println("\tNote: this login is outside working hours and has been recorded.");
   }

   static void denied(String reason) {
      System.out.println("\tAccess denied: " + reason + ".");
   }

   interface SqlWork { void run() throws Exception; }

   /** Runs several statements as one transaction: all are saved, or none are. */
   void inTransaction(SqlWork work) throws Exception {
      _connection.setAutoCommit(false);
      try {
         work.run();
         _connection.commit();
      } catch (Exception e) {
         _connection.rollback();
         throw e;
      } finally {
         _connection.setAutoCommit(true);
      }
   }

   /** Records a TRANSFER with one TRANSFERLINE, made by the logged-in staff member. */
   void recordTransfer(String type, int locationId, int lotId, int qty) throws SQLException {
      int transferId = nextId("transfer", "transfer_id");
      executeUpdate(
         "INSERT INTO transfer (transfer_id, transfer_time, transfer_type, staff_id, location_id) " +
         "VALUES (?, LOCALTIMESTAMP, ?, ?, ?)",
         transferId, type, currentStaffId, locationId);
      executeUpdate(
         "INSERT INTO transferline (transfer_id, lot_id, quantity) VALUES (?, ?, ?)",
         transferId, lotId, qty);
   }

   /** Takes qty units of a lot out of a location; fails if there are not enough. */
   void takeFromInventory(int locationId, int lotId, int qty) throws SQLException {
      int changed = executeUpdate(
         "UPDATE inventory SET quantity = quantity - ? " +
         "WHERE location_id = ? AND lot_id = ? AND quantity >= ?",
         qty, locationId, lotId, qty);
      if (changed == 0)
         throw new SQLException("Not enough units of lot " + lotId + " at that location.");
   }

   // ==================================================================
   // SUPPLY ACTIONS (menu 10 - 12)
   // ==================================================================

   /** 10. Everyone: move units of a lot from Central Pharmacy into a unit cabinet. */
   public static void Restock(EmbeddedSQL esql){
      try{
         int centralId = esql.queryInt(
            "SELECT location_id FROM location WHERE location_type = 'central' ORDER BY location_id LIMIT 1");
         System.out.println("\nUnexpired stock at Central Pharmacy:");
         int rows = esql.executeQuery(INVENTORY_SELECT +
            "WHERE inv.location_id = ? AND inv.quantity > 0 AND lt.exp_date >= CURRENT_DATE " +
            "ORDER BY i.name, lt.exp_date", centralId);
         if (rows == 0) { System.out.println("\tNothing to restock from."); return; }
         int lotId = readInt("Lot id");
         esql.executeQuery(
            "SELECT location_id, name FROM location WHERE location_type = 'unit_cabinet' ORDER BY location_id");
         int cabinetId = readInt("Cabinet location id");
         int qty = readInt("Quantity");
         if (qty <= 0) { System.out.println("\tQuantity must be positive."); return; }

         if (esql.queryInt("SELECT COUNT(*) FROM location WHERE location_id = ? AND location_type = 'unit_cabinet'",
                           cabinetId) == 0) {
            System.out.println("\tThat is not a unit cabinet."); return;
         }
         if (esql.queryInt("SELECT COUNT(*) FROM lot WHERE lot_id = ? AND exp_date < CURRENT_DATE", lotId) > 0) {
            System.out.println("\tThat lot has expired and cannot be restocked."); return;
         }

         esql.inTransaction(() -> {
            esql.takeFromInventory(centralId, lotId, qty);
            esql.executeUpdate(
               "INSERT INTO inventory (location_id, lot_id, quantity) VALUES (?, ?, ?) " +
               "ON CONFLICT (location_id, lot_id) DO UPDATE SET quantity = inventory.quantity + EXCLUDED.quantity",
               cabinetId, lotId, qty);
            esql.recordTransfer("restock", cabinetId, lotId, qty);
         });
         System.out.println("\tMoved " + qty + " units of lot " + lotId + " to location " + cabinetId + ".");
      }catch(Exception e){
         printError(e);
      }
   }

   /** 11. Everyone: take units out of a location (used, expired, or damaged). */
   public static void RemoveItems(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id");
         int rows = esql.executeQuery(INVENTORY_SELECT +
            "WHERE inv.location_id = ? AND inv.quantity > 0 ORDER BY i.name, lt.exp_date", locId);
         if (rows == 0) { System.out.println("\tNothing in stock at that location."); return; }
         int lotId = readInt("Lot id");
         int qty = readInt("Quantity to remove");
         if (qty <= 0) { System.out.println("\tQuantity must be positive."); return; }

         esql.inTransaction(() -> {
            esql.takeFromInventory(locId, lotId, qty);
            esql.recordTransfer("remove", locId, lotId, qty);
         });
         System.out.println("\tRemoved " + qty + " units of lot " + lotId + ".");
      }catch(Exception e){
         printError(e);
      }
   }

   /** 12. Administrators only: create a pending purchase order with one or more items. */
   public static void PlaceOrder(EmbeddedSQL esql){
      try{
         showSuppliers(esql);
         int supplierId = readInt("Supplier id");
         System.out.println("\nItems sold by this supplier:");
         int rows = esql.executeQuery(
            "SELECT item_id, name, unit, unit_cost FROM item WHERE supplier_id = ? ORDER BY item_id",
            supplierId);
         if (rows == 0) { System.out.println("\tThat supplier has no items."); return; }

         // item_id -> quantity; ordering the same item twice adds the quantities
         java.util.Map<Integer, Integer> lines = new java.util.LinkedHashMap<>();
         while (true) {
            int itemId = readInt("Item id to order (0 = done)");
            if (itemId == 0) break;
            if (esql.queryInt("SELECT COUNT(*) FROM item WHERE item_id = ? AND supplier_id = ?",
                              itemId, supplierId) == 0) {
               System.out.println("\tThat item is not sold by this supplier.");
               continue;
            }
            int qty = readInt("Quantity");
            if (qty <= 0) { System.out.println("\tQuantity must be positive."); continue; }
            lines.merge(itemId, qty, Integer::sum);
         }
         if (lines.isEmpty()) { System.out.println("\tNo items, order not placed."); return; }
         java.sql.Date expected = readDate("Expected delivery date");

         int poId = esql.nextId("purchaseorder", "po_id");
         esql.inTransaction(() -> {
            esql.executeUpdate(
               "INSERT INTO purchaseorder (po_id, order_date, expected_date, received_date, status, supplier_id, staff_id) " +
               "VALUES (?, CURRENT_DATE, ?, NULL, 'pending', ?, ?)",
               poId, expected, supplierId, esql.currentStaffId);
            for (java.util.Map.Entry<Integer, Integer> line : lines.entrySet())
               esql.executeUpdate(
                  "INSERT INTO purchaseorderline (po_id, item_id, quantity_ordered) VALUES (?, ?, ?)",
                  poId, line.getKey(), line.getValue());
         });
         System.out.println("\tPurchase order " + poId + " placed with " + lines.size() + " item(s).");
         esql.executeQuery(
            "SELECT i.name AS item, pol.quantity_ordered, " +
            "       (pol.quantity_ordered * i.unit_cost)::NUMERIC(12,2) AS est_cost " +
            "FROM purchaseorderline pol JOIN item i ON i.item_id = pol.item_id " +
            "WHERE pol.po_id = ? ORDER BY i.name", poId);
      }catch(Exception e){
         printError(e);
      }
   }

}//end EmbeddedSQL
