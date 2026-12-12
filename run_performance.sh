#!/bin/sh
# the before/after EXPLAIN ANALYZE comparison. The project database is not touched.
# Start PostgreSQL first:  cs166_db_start
# Output is saved to performance_output.txt. Takes a few minutes.

DB=perf_DB
PSQL="psql -h 127.0.0.1 -p $PGPORT -q"

cd "$(dirname "$0")" || exit 1

# Recreate the performance database from scratch each run
dropdb   -h 127.0.0.1 -p "$PGPORT" --if-exists "$DB"
createdb -h 127.0.0.1 -p "$PGPORT" "$DB" || exit 1

$PSQL -v ON_ERROR_STOP=1 "$DB" -f schema.sql > /dev/null || exit 1
$PSQL -v ON_ERROR_STOP=1 "$DB" -f sample.sql > /dev/null || exit 1

$PSQL "$DB" -f performance.sql 2>&1 | tee performance_output.txt
