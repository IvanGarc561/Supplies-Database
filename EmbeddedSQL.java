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
 *   - Staff     : add staff and change their role privileges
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

   /** Runs a query that returns a single amount of money (NUMERIC). */
   public BigDecimal queryMoney (String query, Object... params) throws SQLException {
      try (PreparedStatement stmt = prepare(query, params);
           ResultSet rs = stmt.executeQuery()) {
         return rs.next() ? rs.getBigDecimal(1) : BigDecimal.ZERO;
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
         //   Administrator     : everything the only role that can update records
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
            if (admin) System.out.println("12. Purchase orders (place / receive / cancel)");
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
                  if (admin) ManageOrders(esql);
                  else denied("only Administrators can manage purchase orders");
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
   /** Reads one line; if the input has ended. */
   static String readLine() throws java.io.IOException {
      String s = in.readLine();
      if (s == null) {
         System.out.println("\nEnd of input. Bye !");
         System.exit(0);
      }
      return s;
   }

   public static int readChoice() {
      int input;
      // returns only if a correct value is given.
      do {
         System.out.print("Please make your choice: ");
         try { // read the integer, parse it and break.
            input = Integer.parseInt(readLine().trim());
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
         String s = readLine();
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

   static int readPositive(String prompt) throws Exception {
      while (true) {
         int n = readInt(prompt);
         if (n > 0) return n;
         System.out.println("\tThe value must be greater than zero.");
      }
   }

   static BigDecimal readMoney(String prompt) throws Exception {
      while (true) {
         try {
            BigDecimal amount = new BigDecimal(readText(prompt));
            if (amount.signum() >= 0) return amount;
            System.out.println("\tThe amount cannot be negative.");
         }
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
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("is still referenced"))
               System.out.println("\tRefused: other records still refer to this one, so it cannot be deleted.");
            else
               System.out.println("\tRefused: an id you entered does not exist.");
         } else if ("23505".equals(state)) {
            System.out.println("\tRefused: a record with that value already exists.");
         } else if ("22001".equals(state)) {
            System.out.println("\tRefused: a value is too long for its field.");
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
      System.out.println("  4. Suppliers");
      System.out.println("  5. Locations");
      System.out.println("  6. Par levels (min / target stock per location)");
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
         case 4:
            if (esql.isAdmin()) InsertSupplier(esql);
            else denied("only Administrators can manage suppliers");
            break;
         case 5:
            if (esql.isAdmin()) InsertLocation(esql);
            else denied("only Administrators can manage locations");
            break;
         case 6:
            if (esql.isAdmin()) InsertParLevel(esql);
            else denied("only Administrators can manage par levels");
            break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   /**
    * Units of lot lt not accounted for: received, minus what is stocked anywhere,
    * minus what was recorded as removed. Restocks only move units so they do not count.
    */
   static final String UNSTOCKED_UNITS =
      "(lt.quantity_received " +
      " - COALESCE((SELECT SUM(inv.quantity) FROM inventory inv WHERE inv.lot_id = lt.lot_id), 0) " +
      " - COALESCE((SELECT SUM(tl.quantity) FROM transferline tl " +
      "             JOIN transfer t ON t.transfer_id = tl.transfer_id " +
      "             WHERE tl.lot_id = lt.lot_id AND t.transfer_type = 'remove'), 0))";

   static int unstockedUnits(EmbeddedSQL esql, int lotId) throws SQLException {
      return esql.queryInt("SELECT " + UNSTOCKED_UNITS + " FROM lot lt WHERE lt.lot_id = ?", lotId);
   }

   /**
    * Records an existing lot at a location where it is not yet stocked, up to the
    * number of its units not accounted for.
    * New lots only enter the system by receiving a purchase order (menu 12).
    */
   static void InsertInventory(EmbeddedSQL esql){
      try{
         System.out.println("\nSTOCK AN EXISTING LOT IN ANOTHER LOCATION");
         int rows = esql.executeQuery(
            "SELECT lt.lot_id, lt.lot_number, i.name AS item, lt.exp_date, lt.quantity_received, " +
            UNSTOCKED_UNITS + " AS available " +
            "FROM lot lt JOIN item i ON i.item_id = lt.item_id " +
            "WHERE " + UNSTOCKED_UNITS + " > 0 ORDER BY lt.lot_id");
         if (rows == 0) {
            System.out.println("\tEvery received unit is already stocked or used, so there is nothing to add.");
            System.out.println("\tTo move stock to a cabinet use 'Restock' (10); new deliveries are received in menu 12.");
            return;
         }
         int lotId = readInt("Lot id");
         if (esql.queryInt("SELECT COUNT(*) FROM lot WHERE lot_id = ?", lotId) == 0) {
            System.out.println("\tNo lot with that id."); return;
         }
         int available = unstockedUnits(esql, lotId);
         if (available <= 0) {
            System.out.println("\tRefused: every unit of lot " + lotId + " is already stocked or used."); return;
         }
         showLocations(esql);
         int locId = readInt("Location id");
         int qty = readPositive("Quantity (at most " + available + ")");

         esql.inTransaction(() -> {
            // Lock the lot and check again, in case someone else stocked it meanwhile.
            esql.queryInt("SELECT lot_id FROM lot WHERE lot_id = ? FOR UPDATE", lotId);
            int now = unstockedUnits(esql, lotId);
            if (qty > now)
               throw new SQLException("Refused: only " + Math.max(now, 0) + " unit(s) of lot " + lotId +
                                      " are not already stocked or used.");
            esql.executeUpdate(
               "INSERT INTO inventory (location_id, lot_id, quantity) VALUES (?, ?, ?)",
               locId, lotId, qty);
         });
         System.out.println("\tInventory record added.");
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
         case 4: SearchSupplier(esql); break;
         case 5: SearchLocation(esql); break;
         case 6: SearchParLevel(esql); break;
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
         case 4:
            if (esql.isAdmin()) UpdateSupplier(esql);
            else denied("only Administrators can manage suppliers");
            break;
         case 5:
            if (esql.isAdmin()) UpdateLocation(esql);
            else denied("only Administrators can manage locations");
            break;
         case 6:
            if (esql.isAdmin()) UpdateParLevel(esql);
            else denied("only Administrators can manage par levels");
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
         int qty = readNonNegative("New quantity");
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
         case 4:
            if (esql.isAdmin()) DeleteSupplier(esql);
            else denied("only Administrators can manage suppliers");
            break;
         case 5:
            if (esql.isAdmin()) DeleteLocation(esql);
            else denied("only Administrators can manage locations");
            break;
         case 6:
            if (esql.isAdmin()) DeleteParLevel(esql);
            else denied("only Administrators can manage par levels");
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
         int units = esql.queryInt(
            "SELECT COALESCE(MAX(quantity), -1) FROM inventory WHERE location_id = ? AND lot_id = ?", locId, lotId);
         if (units < 0) { System.out.println("\tLot " + lotId + " is not stocked at location " + locId + "."); return; }
         if (units > 0)
            System.out.println("\tWarning: " + units + " unit(s) are still on hand; use 'Remove items' (11) " +
                               "to record why they were taken out.");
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
            if (esql.queryInt("SELECT COUNT(*) FROM item WHERE item_id = ?", itemId) == 0) {
               System.out.println("\tNo item with that id."); return;
            }
            if (stillReferenced(esql, "item " + itemId, itemId,
                  "purchase order line", "SELECT COUNT(*) FROM purchaseorderline WHERE item_id = ?",
                  "lot",                 "SELECT COUNT(*) FROM lot WHERE item_id = ?",
                  "par level",           "SELECT COUNT(*) FROM parlevel WHERE item_id = ?"))
               return;
            if (!readYesNo("Delete item " + itemId + "?")) return;
            changed = esql.executeUpdate("DELETE FROM item WHERE item_id = ?", itemId);
         } else if (choice == 2) {
            showCategories(esql);
            int catId = readInt("Category id");
            if (esql.queryInt("SELECT COUNT(*) FROM category WHERE category_id = ?", catId) == 0) {
               System.out.println("\tNo category with that id."); return;
            }
            if (stillReferenced(esql, "category " + catId, catId,
                  "item", "SELECT COUNT(*) FROM item WHERE category_id = ?"))
               return;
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
         if (esql.queryInt("SELECT COUNT(*) FROM staff WHERE staff_id = ?", staffId) == 0) {
            System.out.println("\tNo staff with that id."); return;
         }
         if (staffId == esql.currentStaffId) {
            System.out.println("\tRefused: you cannot delete your own account while logged in."); return;
         }
         if (stillReferenced(esql, "staff " + staffId, staffId,
               "purchase order", "SELECT COUNT(*) FROM purchaseorder WHERE staff_id = ?",
               "transfer",       "SELECT COUNT(*) FROM transfer WHERE staff_id = ?"))
            return;
         if (!readYesNo("Delete staff " + staffId + "?")) return;
         int changed = esql.executeUpdate("DELETE FROM staff WHERE staff_id = ?", staffId);
         System.out.println(changed == 0 ? "\tNo staff with that id." : "\tStaff deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

   // ==================================================================
   // SUPPLIERS, LOCATIONS AND PAR LEVELS
   // (search: everyone; insert / update / delete: Administrators only)
   // ==================================================================

   static String readPhone(String prompt) throws Exception {
      while (true) {
         String s = readText(prompt);
         if (s.matches("[0-9()+\\- .]{7,20}") && s.replaceAll("[^0-9]", "").length() >= 7) return s;
         System.out.println("\tPlease enter a phone number like 951-555-0142.");
      }
   }

   static String readEmail(String prompt) throws Exception {
      while (true) {
         String s = readText(prompt);
         if (s.length() <= 100 && s.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return s;
         System.out.println("\tPlease enter an email like orders@example.com.");
      }
   }

   static int readNonNegative(String prompt) throws Exception {
      while (true) {
         int n = readInt(prompt);
         if (n >= 0) return n;
         System.out.println("\tThe value cannot be negative.");
      }
   }

   /** Text to match with ILIKE: '*' means everything. */
   static String readSearchText(String prompt) throws Exception {
      String s = readText(prompt + " (part of it is fine, * for all)");
      return s.equals("*") ? "%" : "%" + s + "%";
   }

   /**
    * Counts the rows that still refer to a record. Takes pairs of
    * (label, COUNT query with one ? for the id). If any rows refer to it,
    * prints exactly what does and returns true, so the delete is not attempted.
    */
   static boolean stillReferenced(EmbeddedSQL esql, String what, int id, String... labelAndSql) throws SQLException {
      List<String> found = new ArrayList<>();
      for (int k = 0; k < labelAndSql.length; k += 2) {
         int n = esql.queryInt(labelAndSql[k + 1], id);
         if (n > 0) found.add(n + " " + labelAndSql[k] + (n == 1 ? "" : "s"));
      }
      if (found.isEmpty()) return false;
      String list = (found.size() == 1) ? found.get(0)
         : String.join(", ", found.subList(0, found.size() - 1)) + " and " + found.get(found.size() - 1);
      System.out.println("\tRefused: " + what + " cannot be deleted because it still has " + list + ".");
      return true;
   }

   // ---------- Suppliers ----------

   static int showSupplierDetails(EmbeddedSQL esql, String pattern) throws SQLException {
      return esql.executeQuery(
         "SELECT s.supplier_id, s.name, s.supplier_phone AS phone, s.supplier_email AS email, " +
         "       (SELECT COUNT(*) FROM item i WHERE i.supplier_id = s.supplier_id) AS items, " +
         "       (SELECT COUNT(*) FROM purchaseorder po WHERE po.supplier_id = s.supplier_id) AS orders " +
         "FROM supplier s WHERE s.name ILIKE ? ORDER BY s.supplier_id", pattern);
   }

   static void SearchSupplier(EmbeddedSQL esql){
      try{
         printCount(showSupplierDetails(esql, readSearchText("Supplier name")));
      }catch(Exception e){
         printError(e);
      }
   }

   static void InsertSupplier(EmbeddedSQL esql){
      try{
         String name  = readText("Supplier name");
         String phone = readPhone("Phone");
         String email = readEmail("Email");
         int id = esql.nextId("supplier", "supplier_id");
         esql.executeUpdate(
            "INSERT INTO supplier (supplier_id, name, supplier_phone, supplier_email) VALUES (?, ?, ?, ?)",
            id, name, phone, email);
         System.out.println("\tSupplier " + id + " '" + name + "' added.");
      }catch(Exception e){
         printError(e);   // duplicate name / phone / email -> unique violation
      }
   }

   static void UpdateSupplier(EmbeddedSQL esql){
      try{
         showSupplierDetails(esql, "%");
         int id = readInt("Supplier id");
         if (esql.queryInt("SELECT COUNT(*) FROM supplier WHERE supplier_id = ?", id) == 0) {
            System.out.println("\tNo supplier with that id."); return;
         }
         System.out.println("\n  1. Change name");
         System.out.println("  2. Change phone");
         System.out.println("  3. Change email");
         int choice = readChoice();
         int changed;
         if (choice == 1)
            changed = esql.executeUpdate("UPDATE supplier SET name = ? WHERE supplier_id = ?",
                                         readText("New name"), id);
         else if (choice == 2)
            changed = esql.executeUpdate("UPDATE supplier SET supplier_phone = ? WHERE supplier_id = ?",
                                         readPhone("New phone"), id);
         else if (choice == 3)
            changed = esql.executeUpdate("UPDATE supplier SET supplier_email = ? WHERE supplier_id = ?",
                                         readEmail("New email"), id);
         else { System.out.println("Unrecognized choice!"); return; }
         System.out.println(changed == 0 ? "\tNo matching record." : "\tSupplier updated.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void DeleteSupplier(EmbeddedSQL esql){
      try{
         showSupplierDetails(esql, "%");
         int id = readInt("Supplier id");
         if (esql.queryInt("SELECT COUNT(*) FROM supplier WHERE supplier_id = ?", id) == 0) {
            System.out.println("\tNo supplier with that id."); return;
         }
         if (stillReferenced(esql, "supplier " + id, id,
               "item",           "SELECT COUNT(*) FROM item WHERE supplier_id = ?",
               "purchase order", "SELECT COUNT(*) FROM purchaseorder WHERE supplier_id = ?"))
            return;
         if (!readYesNo("Delete supplier " + id + "?")) return;
         esql.executeUpdate("DELETE FROM supplier WHERE supplier_id = ?", id);
         System.out.println("\tSupplier deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

   // ---------- Locations ----------

   static int showLocationDetails(EmbeddedSQL esql, String pattern) throws SQLException {
      return esql.executeQuery(
         "SELECT loc.location_id, loc.name, loc.location_type AS type, " +
         "       (SELECT COALESCE(SUM(inv.quantity), 0) FROM inventory inv " +
         "         WHERE inv.location_id = loc.location_id) AS units_on_hand, " +
         "       (SELECT COUNT(*) FROM parlevel p WHERE p.location_id = loc.location_id) AS par_items " +
         "FROM location loc WHERE loc.name ILIKE ? ORDER BY loc.location_id", pattern);
   }

   static void SearchLocation(EmbeddedSQL esql){
      try{
         printCount(showLocationDetails(esql, readSearchText("Location name")));
      }catch(Exception e){
         printError(e);
      }
   }

   static void InsertLocation(EmbeddedSQL esql){
      try{
         String name = readText("Location name");
         System.out.println("\t  1. Central pharmacy");
         System.out.println("\t  2. Unit cabinet");
         int t = readChoice();
         if (t != 1 && t != 2) { System.out.println("Unrecognized choice!"); return; }
         String type = (t == 1) ? "central" : "unit_cabinet";
         // Restocking always draws from the one central location.
         if (t == 1 && esql.queryInt("SELECT COUNT(*) FROM location WHERE location_type = 'central'") > 0) {
            System.out.println("\tRefused: there is already a central pharmacy; restocking draws from only one.");
            return;
         }
         int id = esql.nextId("location", "location_id");
         esql.executeUpdate(
            "INSERT INTO location (location_id, name, location_type) VALUES (?, ?, ?)", id, name, type);
         System.out.println("\tLocation " + id + " '" + name + "' (" + type + ") added.");
      }catch(Exception e){
         printError(e);   // duplicate name -> unique violation
      }
   }

   static void UpdateLocation(EmbeddedSQL esql){
      try{
         // Only the name can change: switching central <-> cabinet would break restocking.
         showLocationDetails(esql, "%");
         int id = readInt("Location id");
         String name = readText("New name");
         int changed = esql.executeUpdate("UPDATE location SET name = ? WHERE location_id = ?", name, id);
         System.out.println(changed == 0 ? "\tNo location with that id." : "\tLocation renamed.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void DeleteLocation(EmbeddedSQL esql){
      try{
         showLocationDetails(esql, "%");
         int id = readInt("Location id");
         if (esql.queryInt("SELECT COUNT(*) FROM location WHERE location_id = ?", id) == 0) {
            System.out.println("\tNo location with that id."); return;
         }
         if (stillReferenced(esql, "location " + id, id,
               "inventory record", "SELECT COUNT(*) FROM inventory WHERE location_id = ?",
               "transfer",         "SELECT COUNT(*) FROM transfer WHERE location_id = ?",
               "par level",        "SELECT COUNT(*) FROM parlevel WHERE location_id = ?"))
            return;
         if (!readYesNo("Delete location " + id + "?")) return;
         esql.executeUpdate("DELETE FROM location WHERE location_id = ?", id);
         System.out.println("\tLocation deleted.");
      }catch(Exception e){
         printError(e);
      }
   }

   // ---------- Par levels ----------

   /** Par levels with current unexpired stock; locationId 0 = all locations. */
   static int showParLevels(EmbeddedSQL esql, int locationId) throws SQLException {
      return esql.executeQuery(
         "SELECT p.location_id, loc.name AS location, p.item_id, i.name AS item, " +
         "       p.min_lvl, p.target_lvl, " + ON_HAND_SUBQUERY + " AS on_hand " +
         "FROM parlevel p " +
         "JOIN location loc ON loc.location_id = p.location_id " +
         "JOIN item i       ON i.item_id = p.item_id " +
         "WHERE (? = 0 OR p.location_id = ?) " +
         "ORDER BY loc.name, i.name", locationId, locationId);
   }

   /** Reads a minimum and a target with target >= minimum. Returns {min, target}. */
   static int[] readMinTarget() throws Exception {
      while (true) {
         int min = readNonNegative("Minimum level");
         int target = readNonNegative("Target level");
         if (target >= min) return new int[]{ min, target };
         System.out.println("\tThe target level must be at least the minimum level.");
      }
   }

   static void SearchParLevel(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id (0 = all locations)");
         printCount(showParLevels(esql, locId));
      }catch(Exception e){
         printError(e);
      }
   }

   static void InsertParLevel(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id");
         if (esql.queryInt("SELECT COUNT(*) FROM location WHERE location_id = ?", locId) == 0) {
            System.out.println("\tNo location with that id."); return;
         }
         esql.executeQuery(
            "SELECT i.item_id, i.name, c.category_name FROM item i " +
            "JOIN category c ON c.category_id = i.category_id " +
            "WHERE NOT EXISTS (SELECT 1 FROM parlevel p WHERE p.item_id = i.item_id AND p.location_id = ?) " +
            "ORDER BY i.item_id", locId);
         int itemId = readInt("Item id");
         if (esql.queryInt("SELECT COUNT(*) FROM item WHERE item_id = ?", itemId) == 0) {
            System.out.println("\tNo item with that id."); return;
         }
         if (esql.queryInt("SELECT COUNT(*) FROM parlevel WHERE item_id = ? AND location_id = ?", itemId, locId) > 0) {
            System.out.println("\tThat item already has a par level at this location; use Update instead."); return;
         }
         int[] lv = readMinTarget();
         esql.executeUpdate(
            "INSERT INTO parlevel (min_lvl, target_lvl, item_id, location_id) VALUES (?, ?, ?, ?)",
            lv[0], lv[1], itemId, locId);
         System.out.println("\tPar level set: min " + lv[0] + ", target " + lv[1] + ".");
      }catch(Exception e){
         printError(e);
      }
   }

   static void UpdateParLevel(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id");
         if (showParLevels(esql, locId) == 0 || locId == 0) {
            System.out.println("\tNo par levels at that location."); return;
         }
         int itemId = readInt("Item id");
         int[] lv = readMinTarget();
         int changed = esql.executeUpdate(
            "UPDATE parlevel SET min_lvl = ?, target_lvl = ? WHERE item_id = ? AND location_id = ?",
            lv[0], lv[1], itemId, locId);
         System.out.println(changed == 0 ? "\tThat item has no par level at this location."
                                         : "\tPar level updated.");
      }catch(Exception e){
         printError(e);
      }
   }

   static void DeleteParLevel(EmbeddedSQL esql){
      try{
         showLocations(esql);
         int locId = readInt("Location id");
         if (showParLevels(esql, locId) == 0 || locId == 0) {
            System.out.println("\tNo par levels at that location."); return;
         }
         int itemId = readInt("Item id");
         if (!readYesNo("Stop tracking a par level for item " + itemId + " at location " + locId + "?")) return;
         int changed = esql.executeUpdate(
            "DELETE FROM parlevel WHERE item_id = ? AND location_id = ?", itemId, locId);
         System.out.println(changed == 0 ? "\tThat item has no par level at this location."
                                         : "\tPar level deleted.");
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
    * Saves the login in LOGIN_LOG. A trigger flags it if it is outside working hours.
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

   /** 11. Everyone: take units out of a location: used, expired, or damaged. */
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

   /** 12. Administrators only: place, receive, cancel and view purchase orders. */
   public static void ManageOrders(EmbeddedSQL esql){
      if (!esql.isAdmin()) { denied("only Administrators can manage purchase orders"); return; }
      System.out.println("\nPURCHASE ORDERS");
      System.out.println("  1. Place a new order");
      System.out.println("  2. Receive a pending order");
      System.out.println("  3. Cancel a pending order");
      System.out.println("  4. View all orders");
      System.out.println("  0. < Back");
      switch (readChoice()) {
         case 1: PlaceOrder(esql); break;
         case 2: ReceiveOrder(esql); break;
         case 3: CancelOrder(esql); break;
         case 4: ViewOrders(esql); break;
         case 0: break;
         default: System.out.println("Unrecognized choice!");
      }
   }

   /** Pending orders, with how many items and units are on each. */
   static int showPendingOrders(EmbeddedSQL esql) throws SQLException {
      return esql.executeQuery(
         "SELECT po.po_id, s.name AS supplier, po.order_date, po.expected_date, " +
         "       COUNT(pol.item_id) AS items, COALESCE(SUM(pol.quantity_ordered), 0) AS units " +
         "FROM purchaseorder po " +
         "JOIN supplier s ON s.supplier_id = po.supplier_id " +
         "LEFT JOIN purchaseorderline pol ON pol.po_id = po.po_id " +
         "WHERE po.status = 'pending' " +
         "GROUP BY po.po_id, s.name, po.order_date, po.expected_date " +
         "ORDER BY po.expected_date, po.po_id");
   }

   /** Every order with its status, and whether a received order arrived late. */
   static void ViewOrders(EmbeddedSQL esql){
      try{
         int rows = esql.executeQuery(
            "SELECT po.po_id, s.name AS supplier, po.status, po.order_date, po.expected_date, " +
            "       po.received_date, " +
            "       CASE WHEN po.status = 'received' AND po.received_date > po.expected_date " +
            "            THEN 'LATE ' || (po.received_date - po.expected_date) || ' days' " +
            "            WHEN po.status = 'received' THEN 'on time' " +
            "            WHEN po.status = 'pending' AND po.expected_date < CURRENT_DATE THEN 'overdue' " +
            "            ELSE '' END AS delivery, " +
            "       st.name AS ordered_by " +
            "FROM purchaseorder po " +
            "JOIN supplier s ON s.supplier_id = po.supplier_id " +
            "JOIN staff st   ON st.staff_id = po.staff_id " +
            "ORDER BY po.order_date DESC, po.po_id DESC");
         printCount(rows);
      }catch(Exception e){
         printError(e);
      }
   }

   /** One lot to be created when an order is received. */
   static class ReceivedLot {
      int itemId, qty; String lotNumber; java.sql.Date exp; BigDecimal cost;
   }

   /**
    * Receives a pending order: for each item still owed, records the lot(s) that came in,
    * puts them into Central Pharmacy, and marks the order received with its received date.
    * Everything is saved in one transaction.
    */
   static void ReceiveOrder(EmbeddedSQL esql){
      try{
         if (showPendingOrders(esql) == 0) { System.out.println("\tNo pending orders."); return; }
         int poId = readInt("Purchase order id to receive");
         if (esql.queryInt("SELECT COUNT(*) FROM purchaseorder WHERE po_id = ? AND status = 'pending'", poId) == 0) {
            System.out.println("\tThat is not a pending order."); return;
         }
         int centralId = esql.queryInt(
            "SELECT location_id FROM location WHERE location_type = 'central' ORDER BY location_id LIMIT 1");
         if (centralId == 0) { System.out.println("\tThere is no Central Pharmacy location to receive into."); return; }

         java.sql.Date received = readYesNo("Received today?")
            ? new java.sql.Date(System.currentTimeMillis())
            : readDate("Received date");
         if (received.toLocalDate().isAfter(java.time.LocalDate.now())) {
            System.out.println("\tThe received date cannot be in the future."); return;
         }

         // Items on the order and how many units are still owed (lots may already exist for some).
         List<int[]> owed = new ArrayList<>();   // {item_id, units still owed}
         List<String> names = new ArrayList<>();
         try (PreparedStatement stmt = esql.prepare(
                 "SELECT pol.item_id, i.name, pol.quantity_ordered - " +
                 "       COALESCE((SELECT SUM(lt.quantity_received) FROM lot lt " +
                 "                  WHERE lt.po_id = pol.po_id AND lt.item_id = pol.item_id), 0) " +
                 "FROM purchaseorderline pol JOIN item i ON i.item_id = pol.item_id " +
                 "WHERE pol.po_id = ? ORDER BY pol.item_id", poId);
              ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
               owed.add(new int[]{ rs.getInt(1), rs.getInt(3) });
               names.add(rs.getString(2));
            }
         }

         List<ReceivedLot> lots = new ArrayList<>();
         java.util.Set<String> lotNumbers = new java.util.HashSet<>();
         for (int k = 0; k < owed.size(); k++) {
            int itemId = owed.get(k)[0], remaining = owed.get(k)[1];
            System.out.println("\n\tItem " + itemId + " - " + names.get(k) + ": " +
                               Math.max(remaining, 0) + " unit(s) still owed");
            if (remaining <= 0) { System.out.println("\tAlready fully received, skipping."); continue; }
            BigDecimal listCost = esql.queryMoney("SELECT unit_cost FROM item WHERE item_id = ?", itemId);
            // An item may arrive in more than one lot.
            while (remaining > 0) {
               int qty = readInt("Units received in this lot (0 = none / no more)");
               if (qty == 0) break;
               if (qty < 0)          { System.out.println("\tQuantity cannot be negative."); continue; }
               if (qty > remaining)  { System.out.println("\tOnly " + remaining + " unit(s) are still owed."); continue; }
               String lotNumber = readText("Lot number");
               if (lotNumbers.contains(lotNumber) ||
                   esql.queryInt("SELECT COUNT(*) FROM lot WHERE lot_number = ?", lotNumber) > 0) {
                  System.out.println("\tLot number " + lotNumber + " already exists."); continue;
               }
               java.sql.Date exp = readDate("Expiration date");
               if (!exp.after(received)) {
                  System.out.println("\tThat lot would already be expired when received."); continue;
               }
               BigDecimal cost = readYesNo("Unit cost $" + listCost + " (the item's list price)?")
                  ? listCost : readMoney("Unit cost");
               if (cost.signum() < 0) { System.out.println("\tUnit cost cannot be negative."); continue; }

               ReceivedLot lot = new ReceivedLot();
               lot.itemId = itemId; lot.qty = qty; lot.lotNumber = lotNumber; lot.exp = exp; lot.cost = cost;
               lots.add(lot);
               lotNumbers.add(lotNumber);
               remaining -= qty;
            }
            if (remaining > 0)
               System.out.println("\tNote: " + remaining + " unit(s) of this item were not delivered.");
         }
         if (lots.isEmpty() &&
             esql.queryInt("SELECT COUNT(*) FROM lot WHERE po_id = ?", poId) == 0) {
            System.out.println("\tNothing was received, so the order stays pending."); return;
         }
         if (!readYesNo("Mark order " + poId + " as received on " + received + "?")) return;

         esql.inTransaction(() -> {
            // status = 'pending' guards against someone else receiving or cancelling it meanwhile
            int changed = esql.executeUpdate(
               "UPDATE purchaseorder SET status = 'received', received_date = ? " +
               "WHERE po_id = ? AND status = 'pending'", received, poId);
            if (changed == 0) throw new SQLException("Order " + poId + " is no longer pending.");
            for (ReceivedLot lot : lots) {
               int lotId = esql.nextId("lot", "lot_id");
               esql.executeUpdate(
                  "INSERT INTO lot (lot_id, lot_number, exp_date, quantity_received, unit_cost, item_id, po_id) " +
                  "VALUES (?, ?, ?, ?, ?, ?, ?)",
                  lotId, lot.lotNumber, lot.exp, lot.qty, lot.cost, lot.itemId, poId);
               esql.executeUpdate(
                  "INSERT INTO inventory (location_id, lot_id, quantity) VALUES (?, ?, ?)",
                  centralId, lotId, lot.qty);
            }
         });
         System.out.println("\tOrder " + poId + " received: " + lots.size() +
                            " lot(s) added to Central Pharmacy.");
         if (esql.queryInt("SELECT COUNT(*) FROM purchaseorder WHERE po_id = ? AND received_date > expected_date", poId) > 0)
            System.out.println("\tNote: this order arrived after its expected date.");
      }catch(Exception e){
         printError(e);
      }
   }

   /** Cancels a pending order. Refused if any lot has already been received against it. */
   static void CancelOrder(EmbeddedSQL esql){
      try{
         if (showPendingOrders(esql) == 0) { System.out.println("\tNo pending orders."); return; }
         int poId = readInt("Purchase order id to cancel");
         if (esql.queryInt("SELECT COUNT(*) FROM purchaseorder WHERE po_id = ? AND status = 'pending'", poId) == 0) {
            System.out.println("\tOnly pending orders can be cancelled (received or cancelled orders cannot)."); return;
         }
         int lotsReceived = esql.queryInt("SELECT COUNT(*) FROM lot WHERE po_id = ?", poId);
         if (lotsReceived > 0) {
            System.out.println("\tRefused: " + lotsReceived + " lot(s) have already been received on this order. " +
                               "Receive it instead."); return;
         }
         if (!readYesNo("Cancel order " + poId + "?")) return;
         int changed = esql.executeUpdate(
            "UPDATE purchaseorder SET status = 'cancelled' WHERE po_id = ? AND status = 'pending'", poId);
         System.out.println(changed == 0 ? "\tOrder is no longer pending." : "\tOrder " + poId + " cancelled.");
      }catch(Exception e){
         printError(e);
      }
   }

   /** Administrators only: create a pending purchase order with one or more items. */
   static void PlaceOrder(EmbeddedSQL esql){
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
