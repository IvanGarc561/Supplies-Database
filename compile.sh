#!/bin/sh
# Compiles and runs the terminal application.
# Start PostgreSQL first:  cs166_db_start

DB_NAME=${1:-project_DB}

export CLASSPATH=.:/usr/share/java/postgresql-jdbc.jar

javac EmbeddedSQL.java || exit 1
java EmbeddedSQL "$DB_NAME" "$PGPORT" "$USER"
