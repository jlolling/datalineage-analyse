# CLAUDE.md

Library `com.github.jlolling:jlo-talend-analyse` and the Talend component `tAnalyseTalendJobs` (`src/main/components`, doc in `doc/tAnalyseTalendJobs.md`). The library is also used directly inside Talend jobs (tJava/tJavaFlex, see README) to build a data lineage of a Talend project:

- `de.jlo.analyse.talend`: reads a Talend project folder (`Project`, `Job`, `Component`).
  - `AnalyseTables`: tables read, written and created by one job, each with host, database and table name (`DatabaseTable`).
  - `AnalyseEmbeddedJobs`: the jobs called directly by tRunJob. Only direct children on purpose: the analysis runs for every job, the chain comes from all parent → child edges.
- `de.jlo.analyse.sql`: SQL parsing (`StrictSQLParser` on JSqlParser, `SimpleSQLParser`). `StrictSQLParser` handles SELECT, INSERT, UPDATE, DELETE, TRUNCATE, MERGE, REPLACE/UPSERT, CREATE TABLE/VIEW (not DROP, ALTER, SELECT INTO), and the Exasol IMPORT/EXPORT statements (`ExasolImportExportParser`: local Exasol table in the normal lists, the table of the other database as `RemoteTable` with type, AT connection and user; `AnalyseTables` gets its location from `DatabaseLocationResolver.remoteLocation`, shared with tExasolBulkExec); temporary tables of the script are left out (case ignored). A statement JSqlParser cannot parse falls back to regular expressions (`parseStatementFromCodeSimple`) and is logged as error. The parser runs in a daemon thread with timeout: it does not react to interrupts.
- `de.jlo.analyse.tableau`: tables used by Tableau workbooks and datasources.

- `AnalyseProject`: all jobs of a project (latest version) for the component: rows for TABLES (job, table, database, `host/database`, read/write/create/drop) and JOB_CHAIN (parent, child), delivered together by `next()`.

Java 17, build `mvn clean install`: tests, the jar, the shaded jar with classifier `all`, then the cimt-talendcomp-maven-plugin 5.0 assembles the component (project jar plus runtime dependencies, IMPORTS rewritten) and copies it to `${custom_component_folder}`. The component needs the plain project jar, not the shaded one. log4j is `provided` (the job brings it).

## Table analysis

- `src/main/resources/table-components.properties` maps per component name: `QUERY`, `SOURCE_TABLE`, `TARGET_TABLE` (parameters with SQL or table names), `SOURCE_CONN`/`TARGET_CONN` (parameter naming the connection component), `HOST`, `DBNAME`, `SCHEMA`, `USE_ALWAYS_CONN`, `USE_EXISTING_CONNECTION`. Several parameter names are separated by comma (first with value wins); `NAME$.json.path` reads a value inside a JSON parameter (Talend component kit components).
- `AnalyseTables.getDatabaseLocation` follows the connection reference and returns a `DatabaseLocation` (host, database, default schema); `DatabaseLocation.createTable` splits qualified names (MySQL `db.table`, others `db.schema.table`).
- `DB_TYPE` (ORACLE, MYSQL, POSTGRESQL, MSSQL, DB2, EXASOL, REDSHIFT, SNOWFLAKE, JDBC) switches to `DatabaseLocationResolver`: database name as own field, host without port, default schema per type (PostgreSQL `public`, MSSQL `dbo`, Oracle/DB2 the user). JDBC URLs are parsed by `JdbcUrlParser` (`JDBC_URL` names the parameter). Talend keeps values of hidden parameters, so decide by the setting that hides them (e.g. Oracle `CONNECTION_TYPE`).
- Names are case-insensitive: `DatabaseTable` stores host, database and table name in lower case (all databases, also Tableau), equals/hashCode compare ignoring case.
- SNOWFLAKE reads host (account), database and schema from the configured `HOST`, `DBNAME`, `SCHEMA` parameters: the names differ between connection and other components, and the values are either parameters of their own (`connection.account`) or inside the JSON parameter `PROPERTIES` (both are configured, comma separated).
- `<KEY>_IF` / `<KEY>_IF_NOT` make `QUERY`, `SOURCE_TABLE`, `TARGET_TABLE`, `CREATE_TABLE` conditional (parameter is true, or `param=V1|V2`, several joined with ` and `), following the rule that hidden values must have no effect. A check box condition on a parameter the component does not have (older component versions) decides nothing; a value condition (`param=V1|V2`) on a missing parameter is false (e.g. `TABLE_ACTION` defaults to `NONE`). Example: the TableTransfer components use `SOURCE_QUERY` only with `USE_QUERY`, else `SOURCE_TABLE`, and no target table in backup only mode. `USE_CONN_IF_SET=true` for components without a "use existing connection" check box (Snowflake).
- `DROP_TABLE` (same conditions syntax) lists dropped tables: the drop and create table actions of output, bulk and Snowflake components and tCreateTable (`DROP_IF_EXIST_CREATE`); DROP TABLE in SQL comes from `StrictSQLParser.getTablesDropped()`. IO_TYPE `drop` in tAnalyseTalendJobs.
- `CREATE_TABLE` is the key for created tables (tCreateTable; output and bulk components with a creating `TABLE_ACTION`, not with `PARALLELIZE`, which hides it; tSnowflakeOutput with `tableAction`). The MSSQL bulk components name the schema `DB_SCHEMA`; `tMSSqlBulkExec` writes only with `ACTION` INSERT/UPDATE.
- `REMOTE_IMPORT=EXASOL` (tExasolBulkExec): the source of an import from a remote database is read with its own location (`DatabaseLocationResolver.resolveExasolRemoteImport`: `REMOTE_EXA_HOST`, `REMOTE_ORA_URL`, `REMOTE_JDBC_URL`, none with `REMOTE_USE_EXISTING_CONNECTION`), table (`SOURCE_SCHEMA_DB`, `SOURCE_TABLE`) or `SOURCE_QUERY` with `USE_SELF_DEFINED_SELECT`.
- Configured table names are cleaned of enclosures (`"T"`, Java escaped `\"T\"`, `` `t` ``, `[t]`) like the names from SQL.
- `VARIANT_PARAM` lets a parameter select settings: `tCreateTable.VARIANT_PARAM=DBTYPE` reads `tCreateTable[DBORACLE].TARGET_CONN` etc. before `tCreateTable.TARGET_CONN`. A component whose connection parameter is not configured (unsupported variant) gets no host/database instead of an error; a configured but missing connection component is an error.
- Components without `DB_TYPE` keep the legacy way: `HOST`, `DBNAME`, `SCHEMA` keys, the database becomes the prefix of the table name and `getDatabaseName()` is null.
- Component names must match the `.item` exactly (e.g. `tMSSqlInput`, not `tMssqlInput`). Generic tDB* components are stored with the concrete name (`tMysqlConnection` with unique name `tDBConnection_1`).

## Tests

The JET templates are tested with mock-talend-javajet: `de.jlo.analyse.component.TestTemplates` (all phases with defaults) and `TestTemplatesGenerated` (generated code compiled and run against the test project). New jobs in `src/test/resources/TEST` change the counts expected there and in `TestAnalyseProject`.

JUnit 4. `src/test/resources/TEST` is a small Talend project; adding a job there changes the job count in `TestProject`. Synthetic jobs (`test_oracle_tables`, `test_db_types`, `test_bulk_tables`) only need the `node`/`elementParameter` elements that are analysed. The Tableau tests copy their resources to `/tmp`.
