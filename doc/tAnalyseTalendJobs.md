# tAnalyseTalendJobs

Analyses all jobs of a Talend or Talaxie project and delivers the data lineage in two output flows:
the tables every job reads, writes and creates, and the jobs every job calls with tRunJob.

The component reads the project folder directly, Talend Studio is not needed.
Each job is analysed in its latest version.

## Basic settings

| Parameter | Description |
|---|---|
| Project folder | The folder of the project, the one containing `talend.project` (e.g. `<workspace>/MY_PROJECT`). |
| Context names | Context values in the jobs (host, database, table names in context variables) are taken from these contexts. Several names comma separated, the first one a job has is used. Default `"Default"`. |
| Die on error | Checked (default): a job that cannot be analysed stops the component. Unchecked: the job is skipped, the error is in `ERROR_MESSAGE` and counted in `NB_ERRORS`. |

## Advanced settings

| Parameter | Description |
|---|---|
| Job name filter | Regular expression, only jobs whose name contains a match are analysed. Empty: all jobs. Use `^name$` for an exact name. |

## Output flows

Both flows are optional. Every row of one flow is independent of the row of the other flow delivered at the same time.

### TABLES

| Column | Description |
|---|---|
| JOB_NAME | The job using the table. |
| DATABASE | Database name (PostgreSQL database, MS SQL Server database, Snowflake database, MySQL database …), null if not known. Always null for Oracle. |
| SCHEMA | Schema, null if not known (always null for MySQL and MariaDB, where the database is the schema). Oracle: the instance (SID, service name or TNS alias); the Oracle schema of the table is not delivered. |
| TABLE_NAME | Table name without schema. A table name computed at runtime (e.g. `((String)globalMap.get("name"))`) is delivered as written, without SCHEMA. |
| LOCATION | Host of the database (without port, e.g. `orahost1`, Exasol `exa9`). Oracle with only a TNS alias (OCI): the TNS alias. Null if not known. The database is not part of it, it is in DATABASE (Oracle: the instance in SCHEMA). |
| IO_TYPE | `read`, `write`, `create` or `drop`. |

All names are in lower case. A table written and created by the same job gets two rows. For components without known database type (generic tDB components, SAP, tSQLScriptParser) the first part of a qualified name is delivered as SCHEMA, also if it is the database. `drop` comes from DROP TABLE in SQL, from renamed tables (ALTER TABLE ... RENAME TO, RENAME TABLE, MSSQL `sp_rename`: old name `drop`, new name `create`) and from the table action drop and create (then the table also gets a `create` row).
Which components are analysed and how host, database and schema are found is described in the [README](../README.md#host-database-and-schema).

### JOB_CHAIN

| Column | Description |
|---|---|
| PARENT_JOB | The job containing the tRunJob. |
| CHILD_JOB | The job called by the tRunJob. |

Only direct calls are delivered. Because every job is analysed, the whole chain is the set of all rows
(parent → child → grandchild …).

## Return values

| Name | Description |
|---|---|
| NB_JOBS | Number of analysed jobs. |
| TABLES_NB_LINE | Number of rows in the flow TABLES. |
| JOB_CHAIN_NB_LINE | Number of rows in the flow JOB_CHAIN. |
| NB_ERRORS | Number of jobs that could not be analysed (only with Die on error unchecked). |
| ERROR_MESSAGE | The error message(s). |
