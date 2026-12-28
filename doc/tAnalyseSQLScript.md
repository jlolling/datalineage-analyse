# tAnalyseSQLScript

Analyses SQL scripts and delivers the tables they read, write, create and drop,
each with database, schema and table name.

The scripts are analysed with the `StrictSQLParser` of this library (JSqlParser, with a fallback on regular expressions
for statements it cannot parse). Nothing is executed, no database connection is needed.

## Basic settings

| Parameter | Description |
|---|---|
| SQL script or folder | A SQL script, or a folder: then all files of the folder matching the file name pattern are analysed (sorted by path). |
| File name pattern | Only for a folder: glob pattern of the file names, case ignored. Default `"*.sql"`. Several patterns: `"*.{sql,ddl}"`. |
| Include sub folders | Only for a folder: the scripts of all sub folders are analysed too. |
| Default database | Database of tables written without database (e.g. the database the scripts run in). Empty: DATABASE is null for them. |
| Default schema | Schema of tables written without schema. Empty: SCHEMA is null for them. |
| Database and schema are the same | For MySQL and MariaDB: in `db.table` the first part is the database, SCHEMA is always null. |
| Die on error | Checked (default): a script that cannot be read stops the component. Unchecked: the script is skipped, the error is in `ERROR_MESSAGE` and counted in `NB_ERRORS`. |

## Advanced settings

| Parameter | Description |
|---|---|
| Encoding | Encoding of the scripts, default `"UTF-8"`. |

## Output flow

| Column | Description |
|---|---|
| SCRIPT | Path of the script. |
| DATABASE | Database: from the name in the SQL (`database.schema.table`) or the default database, null if not known. |
| SCHEMA | Schema: from the name in the SQL (`schema.table`) or the default schema, null if not known. |
| TABLE_NAME | Table name without database and schema. |
| IO_TYPE | `read`, `write`, `create` or `drop`. |

All names are in lower case. A table used in several ways by one script gets one row per way (e.g. CREATE TABLE AS SELECT: `create` and `write`).
A name with more than three parts (MS SQL Server linked server `server.database.schema.table`) keeps the leading parts in DATABASE (`server.database`).
Temporary tables of the script (CREATE TEMPORARY TABLE, MSSQL `#t`) are left out.
The tables of the other database of an Exasol IMPORT or EXPORT are not delivered (only the Exasol table).
Which SQL statements are understood is described in the [README](../README.md#analysing-sql).

## Return values

| Name | Description |
|---|---|
| NB_SCRIPTS | Number of analysed scripts. |
| NB_LINE | Number of rows. |
| NB_ERRORS | Number of scripts that could not be read (only with Die on error unchecked). |
| NB_PARSER_ERRORS | Number of scripts with statements JSqlParser could not parse (analysed by regular expressions, the result may be incomplete). |
| ERROR_MESSAGE | The error message(s). |
