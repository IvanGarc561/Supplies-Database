# Supplies for Medical Database

A PostgreSQL database and Java terminal application (JDBC) for tracking medical clinic supplies: inventory lots, categories, staff roles, purchase orders, transfers, and audit logs. See [REPORT.md](REPORT.md) for the full design (ER diagram, constraints, queries, performance results).

## Requirements

- PostgreSQL (server plus `psql`, `createdb`, `dropdb`)
- Java JDK (`javac`, `java`)
- PostgreSQL JDBC driver at `/usr/share/java/postgresql-jdbc.jar`
- Environment variables `$PGPORT` and `$USER` set

On the CS166 lab machines all of this is already installed and `cs166_db_start` sets up `$PGPORT`.

## Setup

Run these from the project directory.

1. Start PostgreSQL:

   ```sh
   cs166_db_start
   ```

2. Create the database:

   ```sh
   createdb -h 127.0.0.1 -p $PGPORT project_DB
   ```

3. Load the schema, sample data, and triggers. Keep this order, because `triggers.sql` must run after `sample.sql` so the sample rows are not logged:

   ```sh
   for f in schema.sql sample.sql triggers.sql; do
       psql -h 127.0.0.1 -p $PGPORT project_DB -f $f
   done
   ```

## Run the program

```sh
./compile.sh project_DB
```

The script compiles `EmbeddedSQL.java` and starts the program. The database name is optional and defaults to `project_DB`.

At the login prompt, enter a staff id from the list shown. The sample data includes:

| Staff id | Name          | Role              |
|----------|---------------|-------------------|
| 1, 2     | Priya Raman, Daniel Okafor | Student Assistant |
| 3, 4     | Mei Tanaka, Carlos Rivera  | Medical Staff     |
| 5        | Helen Brooks  | Administrator     |

What each role can do depends on the role. Use the Administrator (id 5) to see every menu option.

## Optional: run the tests

```sh
psql -h 127.0.0.1 -p $PGPORT project_DB -f tests.sql
```

Run this after the three setup files. It shows the sample data, then tries operations the database must refuse. The `ERROR` messages in the output are expected. The expected output is in [test.output.txt](test.output.txt).

## Optional: performance test

```sh
./run_performance.sh
```

This builds a separate `perf_DB` database with a large dataset and compares `EXPLAIN ANALYZE` results with and without the secondary indexes. It does not touch `project_DB`. It takes a few minutes, and the output is saved to [performance_output.txt](performance_output.txt).

## Files

| File | Purpose |
|------|---------|
| [schema.sql](schema.sql) | Tables, constraints, indexes |
| [sample.sql](sample.sql) | Sample data |
| [triggers.sql](triggers.sql) | After-hours login flag and inventory change log |
| [tests.sql](tests.sql) | Constraint and trigger tests |
| [performance.sql](performance.sql) | Index performance comparison |
| [EmbeddedSQL.java](EmbeddedSQL.java) | Terminal application |
| [compile.sh](compile.sh) | Compile and run the application |
| [run_performance.sh](run_performance.sh) | Run the performance comparison |

## Starting over

To reset the database to its original state:

```sh
dropdb -h 127.0.0.1 -p $PGPORT project_DB
```

Then repeat the Setup steps.

## Troubleshooting

- **Connection refused**: PostgreSQL is not running. Run `cs166_db_start`.
- **`$PGPORT` is empty**: start PostgreSQL first, or open a new shell after starting it.
- **`database "project_DB" already exists`**: drop it with the command above, or skip step 2.
- **`ClassNotFoundException: org.postgresql.Driver`**: the JDBC jar is not at `/usr/share/java/postgresql-jdbc.jar`. Edit `CLASSPATH` in [compile.sh](compile.sh).
