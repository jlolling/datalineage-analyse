# Purpose
This library contains analyse features for
* Talend Jobs
* SQL Scripts
* Tableau workbooks and datasources

# Talend component tAnalyseTalendJobs
The component analyses all jobs of a project folder and delivers two flows:
TABLES (JOB_NAME, DATABASE, SCHEMA, TABLE_NAME, LOCATION, IO_TYPE read/write/create/drop) and JOB_CHAIN (PARENT_JOB, CHILD_JOB).
See [doc/tAnalyseTalendJobs.md](doc/tAnalyseTalendJobs.md).

# Talend component tAnalyseTalendJobsContext
Collects the values of context variables from a flow (one row per variable) for tAnalyseTalendJobs,
e.g. the context of a task of the Talend Management Console.
See [doc/tAnalyseTalendJobsContext.md](doc/tAnalyseTalendJobsContext.md).

# Talend component tAnalyseSQLScript
The component analyses one SQL script or all scripts of a folder and delivers one flow:
SCRIPT, DATABASE, SCHEMA, TABLE_NAME, IO_TYPE (read/write/create/drop).
See [doc/tAnalyseSQLScript.md](doc/tAnalyseSQLScript.md).

`mvn clean install` builds the components and copies them into the Studio custom component folder (`custom_component_folder` in `~/.m2/settings.xml`).

# Analysing Talend Jobs
The examples below use the library directly in tJava/tJavaFlex. The library jar with all dependencies is `jlo-talend-analyse-<version>-all.jar`.
## Initialize Project
The first thing to do is to initialize a Project object by the Talend project root folder (where the file talend.project is located).
```
// initialize the project and if this was already done in e.g. parent jobs return the already initialized Project.
de.jlo.analyse.talend.Project project = de.jlo.analyse.talend.Project.getProject(context.talend_project_root_folder); // typically use a context var to refer to the folder
project.setDefaultContext("production,Default"); // set the default context names necessary later to fetch the context values
if (project.getCountJobs() == 0) { // check if the
  throw new Exception("Project does not have no jobs! Check the project root path: " + context.talend_project_root_folder);	
}
```

## Read embedded jobs for job identified by name
You need to habe the job name as String (e.g. in a context variable). The following code runs for one job name
```
// get the project (if it is not already done it will be done)
de.jlo.analyse.talend.Project project = de.jlo.analyse.talend.Project.getProject(context.talend_project_root_folder);
if (project.getCountJobs() == 0) {
	throw new Exception("Project does not have no jobs! Check the project root path: " + context.talend_project_root_folder);	
}
de.jlo.analyse.talend.Job job = project.getLatestJob(context.job_name);
if (job == null) {
	throw new Exception("Job with name: " + context.job_name + " does not exist");
}
log.info("Start analysing job: " + job.getJobName());
// Create a parser for analyse embedded jobs
de.jlo.analyse.talend.AnalyseEmbeddedJobs parser = new de.jlo.analyse.talend.AnalyseEmbeddedJobs(job);
globalMap.put("parser", parser); // put the parser to the globalMap because we need more the one flow out of it
try {
	parser.analyse();
} catch (Exception e) {
	globalMap.put("errorLog", e.getMessage());
}
```
### Get the embedded jobs in a flow
Now in a new flow get the parser and get the job chain
Do it in a tJavaFlex in the Start part
```
de.jlo.analyse.talend.AnalyseEmbeddedJobs parser = (de.jlo.analyse.talend.AnalyseEmbeddedJobs) globalMap.get("parser");
List<String> jobs = parser.getEmbeddedJobNames();
for (String job : jobs) {
```
In the Main part set the value for the schema column "child_job_name" in the flow named here "read" 
```
read.child_job_name = job;
```
In the End part close the loop
```
}
```

## Analyse the read/written/created tables of a job
This analysis works for one job. You need to iterate through the jobs in a parent job and run this analysis in a child job running for one job.
```
de.jlo.analyse.talend.Project project = de.jlo.analyse.talend.Project.getProject(context.talend_project_root_folder);
project.setDefaultContext("production,Default");
if (project.getCountJobs() == 0) {
	throw new Exception("Project does not have no jobs! Check the project root path: " + context.talend_project_root_folder);	
}
de.jlo.analyse.talend.Job job = project.getLatestJob(context.job_name);
if (job == null) {
	throw new Exception("Job with name: " + context.job_name + " does not exist");
}
globalMap.put("job", job);
// the context of this analysis: Project.getProject keeps the project and its jobs for the whole Java process,
// do not change the context of the shared job (addReplaceContextVariable), the values would stay for the next analyses
globalMap.put("jobContext", job.readContext("production,Default"));
```
### Add the task specific context to the job
Because table names could be potentially build by context variables and and also one job could work for different tables in different task it is important to run this analysis in context of a task and provide the whole task-specific context variables to the job. The next code assumes you read in a flow the context variables (parameter name and value) and let the flow end in a tJavaRow.
One good choice is to read them from the TMC via TMC API (get tasks). The component tAnalyseTalendJobsContext together with tAnalyseTalendJobs does all of this without code.
```
@SuppressWarnings("unchecked")
java.util.List<de.jlo.analyse.talend.ContextParameter> jobContext = (java.util.List<de.jlo.analyse.talend.ContextParameter>) globalMap.get("jobContext");
de.jlo.analyse.talend.ContextParameter p = new de.jlo.analyse.talend.ContextParameter(input_row.parameter_name);
p.setValue(input_row.parameter_value);
if (p.getValue() != null) { // an empty value keeps the value of the job
	jobContext.remove(p); // same name
	jobContext.add(p);
}
```
### Analyse the table usage
Now analyse the job for table usage. We use here the Job object previously put into the globalMap.
We keep the new parser in the globalMap to use it in various flows for the results.
```
de.jlo.analyse.talend.Job job = (de.jlo.analyse.talend.Job) globalMap.get("job");
log.info("Start analysing job: " + job.getJobName());
@SuppressWarnings("unchecked")
java.util.List<de.jlo.analyse.talend.ContextParameter> jobContext = (java.util.List<de.jlo.analyse.talend.ContextParameter>) globalMap.get("jobContext");
de.jlo.analyse.talend.AnalyseTables parser = new de.jlo.analyse.talend.AnalyseTables(job, jobContext);
globalMap.put("parser", parser); // put the parser to the globalMap to have it later
globalMap.remove("errorLog");
try {
	parser.analyseTables();
} catch (Exception e) {
	globalMap.put("errorLog", e.getMessage());
}
```
Now we are ready to get the results.
### Get the tables read
Get the tables read first
In a tJavaFlex add this to the Start part:
```
de.jlo.analyse.talend.AnalyseTables parser = (de.jlo.analyse.talend.AnalyseTables) globalMap.get("parser");
List<de.jlo.analyse.DatabaseTable> tables = parser.getListInputTables(); // get the read tables
for (de.jlo.analyse.DatabaseTable table : tables) {
```
In the same tJavaFlex add this to the Main part. It assumes the flow is named "read"
The flow needs a variable table_name for the table and database_host for the database (a job can use tables from many differnt database and we differentiate between them by the host.
The database and also the db schema name is part of the table name.
```
read.table_name = table.getTableName();
read.database_host = table.getDatabaseHost();
read.database_name = table.getDatabaseName(); // null if the database is part of the table name (see below)
```
### Get the tables written
In a tJavaFlex add this to the Start part:
```
de.jlo.analyse.talend.AnalyseTables parser = (de.jlo.analyse.talend.AnalyseTables) globalMap.get("parser");
List<de.jlo.analyse.DatabaseTable> tables = parser.getListOutputTables(); // get the written tables
for (de.jlo.analyse.DatabaseTable table : tables) {
```
In the same tJavaFlex add this to the Main part. It assumes the flow is named "write"
The flow needs a variable table_name for the table and database_host for the database (a job can use tables from many differnt database and we differentiate between them by the host.
The database and also the db schema name is part of the table name.
```
write.table_name = table.getTableName();
write.database_host = table.getDatabaseHost();
write.database_name = table.getDatabaseName(); // null if the database is part of the table name (see below)
```
### Get the tables created/dropped
In a tJavaFlex add this to the Start part:
```
de.jlo.analyse.talend.AnalyseTables parser = (de.jlo.analyse.talend.AnalyseTables) globalMap.get("parser");
List<de.jlo.analyse.DatabaseTable> tables = parser.getListCreateTables(); // get the created tables
for (de.jlo.analyse.DatabaseTable table : tables) {
```
In the same tJavaFlex add this to the Main part. It assumes the flow is named "create"
The flow needs a variable table_name for the table and database_host for the database (a job can use tables from many differnt database and we differentiate between them by the host.
The database and also the db schema name is part of the table name.
```
create.table_name = table.getTableName();
create.database_host = table.getDatabaseHost();
create.database_name = table.getDatabaseName(); // null if the database is part of the table name (see below)
```

### Host, database and schema
`DatabaseTable` has three parts: `getDatabaseHost()` (without port), `getDatabaseName()` and `getTableName()` (schema.table if the schema is known).
`toString()` gives `host/database:schema.table`. All names are in lower case, so the same table written differently in jobs is one table.

The location is taken from the component or, if it uses an existing connection, from the connection component.
Which parameters are read is configured per component in `src/main/resources/table-components.properties` (`DB_TYPE`).

| Database | Database name | Default schema (table name without schema) |
|---|---|---|
| Oracle | SID/service name (Host and Database), OCI: local service name (no host), Custom (RAC) and Wallet: from the JDBC URL | Schema, else the user |
| MySQL, MariaDB | Database; in `db.table` the first part is the database | none (table name without schema) |
| PostgreSQL | Database; in `db.schema.table` the first part | Schema, else `public` |
| MS SQL Server | Database; in `db.schema.table` the first part | Schema, else `dbo` |
| DB2 | Database | Table schema, else the user |
| Amazon Redshift | Database; in `db.schema.table` the first part | Schema, else `public` |
| Snowflake | Database (the host is the account) | Schema |
| Exasol | none (Exasol has no database names) | Schema |
| SAP RFC (tSAPRFCConnection) | System ID: message server *System ID*, application server *R3 name* (tSAPRFCConnection 4.3 or later) | none |
| JDBC (tJDBC, JDBC component kit) | from the JDBC URL (oracle, mysql, mariadb, postgresql, redshift, sqlserver, jtds, db2, exa, sap (HANA), snowflake and other `jdbc:x://host:port/database` URLs) | from the URL (e.g. `currentSchema`), else as above |

In the component tAnalyseTalendJobs an Oracle table has no DATABASE: the instance (SID, service name or TNS alias) is delivered as SCHEMA, LOCATION is the host (with only a TNS alias: the alias), the Oracle schema is left out. `DatabaseTable.isOracle()` marks these tables, `getDatabaseName()` stays the instance.

tCreateTable is supported for Oracle, MS SQL Server, MySQL, Exasol, DB2, PostgreSQL, Redshift and Snowflake (its parameter Database type decides which connection is used). The output and bulk components (tOracleOutput, tMysqlOutput, tPostgresqlOutput, tMSSqlOutput, tDB2Output, tExasolOutput, tRedshiftOutput, tSnowflakeOutput, the BulkExec and OutputBulkExec components of Oracle, MySQL, PostgreSQL, MS SQL Server and Redshift, tExasolBulkExec) write their table and also list it as created if the action on table creates it (Create table, Create table if does not exist, Drop and create table, Drop table if exists and create), but not with parallel execution, which hides the action on table. CREATE TABLE t LIKE s (MySQL, Exasol, DB2, Snowflake; PostgreSQL `CREATE TABLE t (LIKE s ...)`) lists t as created, s is not read (only its structure is copied). DB2 MERGE (also ELSE IGNORE, SIGNAL SQLSTATE, USING TABLE (select ...), SET (a, b) = (...)) writes the target and reads the source tables. PostgreSQL MERGE (also DO NOTHING, INTO ONLY, OVERRIDING SYSTEM VALUE, NOT MATCHED BY SOURCE, RETURNING) writes the target. MS SQL Server MERGE (also without INTO, with TOP, WITH (HOLDLOCK), WHEN NOT MATCHED BY TARGET / BY SOURCE, INSERT DEFAULT VALUES, OPTION) writes the target, an OUTPUT ... INTO table is written too; temporary tables (`#t`) are never listed. Oracle INSERT ALL / INSERT FIRST (also with WHEN ... THEN and ELSE) writes all target tables and reads the tables of its query. Redshift COPY t FROM 's3://...' (also DynamoDB, manifest, PostgreSQL COPY t FROM STDIN or a file) writes the table, not with NOLOAD (only checks the files); PostgreSQL COPY t TO and COPY (select ...) TO read the tables. Redshift UNLOAD ('select ...') TO 's3://...' reads the tables of the query (the target is a file). Snowflake COPY INTO: loading into a table (from a stage, URL or a query on a stage) writes the table (not with VALIDATION_MODE, which only checks the files), unloading to a stage or URL reads the source table or the tables of the query. Snowflake JSON paths (`v:customer.name::string`) and stages (`FROM @stage/path`) are parsed without errors; a stage is a file and no table. MERGE INTO (also Snowflake with several WHEN clauses, AND conditions, DELETE, UPDATE/INSERT ALL BY NAME) writes the target, the USING table or query and subqueries in the WHEN clauses are read. PostgreSQL INSERT ... ON CONFLICT ... DO NOTHING / DO UPDATE writes the table, tables of subqueries in DO UPDATE are read. INSERT OVERWRITE (Hive, Spark, Databricks, Snowflake: `INSERT OVERWRITE [INTO] [TABLE] t [PARTITION (...)]`, also `INSERT INTO TABLE t` and the Hive multi insert `FROM s INSERT OVERWRITE TABLE t1 SELECT ... INSERT INTO TABLE t2 SELECT ...`) writes the table; `INSERT OVERWRITE [LOCAL] DIRECTORY` writes a file and lists only the tables read. CREATE TABLE ... AS SELECT lists the table as created and written (only created with WITH NO DATA or DEFINITION ONLY). SELECT ... INTO table (MSSQL, PostgreSQL) lists the table as created and written as well; variables and temporary tables (`#t`, INTO TEMP) are left out. `getListDropTables()` lists the tables dropped: DROP TABLE in SQL (not temporary tables of the script), renamed tables (ALTER TABLE ... RENAME TO, RENAME TABLE, MSSQL `EXEC sp_rename 'old', 'new'`: the old name dropped, the new name created) and the actions on table Drop and create / Drop table if exists and create (also tCreateTable), which also list the table as created. tMSSqlBulkExec writes only with the actions Insert and Update (not with Export); tExasolBulkExec importing from a remote database (Exasol, Oracle, JDBC) also reads its source table or own select there: host and database come from the remote host or URL (Oracle: default schema is the remote user); with an existing connection of Exasol only its name is known, the source is listed without host and database. The Exasol statements IMPORT and EXPORT in SQL (e.g. tExasolRow) are analysed too: the table in Exasol is written (IMPORT INTO) or read (EXPORT table or query), the table of the other database (FROM / INTO EXA, ORA or JDBC AT ..., TABLE or STATEMENT, CREATED BY) gets host and database from the AT clause; a connection object name gives no host and database. Imports from and exports to files list only the Exasol table. With other database types the created table is listed without host and database. Table names computed at runtime (e.g. `((String)globalMap.get("name"))`) are listed as written, with host and database of the connection.

The TableTransfer components (tMysqlTableTransfer, tPostgresqlTableTransfer and tDBTableTransfer for all other databases) read the source query only with *Use query*, otherwise the source table, and write no target table in backup only mode.

SAP RFC (tSAPRFCConnection): the system id (message server: System ID, application server: R3 name) is the database, SAP tables have no schema. Components without `DB_TYPE` (generic tDB components, tSQLScriptParser) keep the old way: `getDatabaseName()` is null and the database name is the first part of the table name.

Context variables without a value become `%`.

# Analysing SQL

`StrictSQLParser` lists the tables of SQL statements or scripts. `getTablesRead()`, `getTablesWritten()`, `getTablesCreated()` and `getTablesDropped()` return `SQLTable` objects, the name split into database, schema and table like it is done for the tables of components. `getAbsoluteTablesRead()`, `getAbsoluteTablesWritten()`, `getAbsoluteTablesCreated()` and `getAbsoluteTablesDropped()` return the same tables as strings `database.schema.table` (`SQLTable.getAbsoluteName()`):

```java
StrictSQLParser parser = new StrictSQLParser();
parser.setDefaultSchema("dbo");       // for tables without schema
parser.setDefaultDatabase("sales");   // for tables without database, e.g. the database of the connection
parser.parseScriptFromCode("insert into archive.dbo.orders_old select * from orders");
for (SQLTable t : parser.getTablesRead()) {
    t.getDatabaseName();  // sales
    t.getSchemaName();    // dbo
    t.getTableName();     // orders
    t.getAbsoluteName();  // sales.dbo.orders
}
parser.getAbsoluteTablesWritten();    // [archive.dbo.orders_old]
```

`database.schema.table` sets all three parts, `schema.table` schema and table (database: the default database), `table` only the table. Parts that are not known (no default database or schema) are left out of the absolute name, e.g. `dbo.orders` or `orders`. For MySQL and MariaDB, where database and schema are the same, call `setSchemaIsDatabase(true)`: then `database.table` is database and table, the schema is null and the absolute name is `database.table`. A name with more than three parts (MS SQL Server linked server `server.database.schema.table`) keeps the leading parts in the database (`server.database`). The parts keep the case of the statement, `equals` ignores it.

Up to version 2.4 `getTablesRead()` etc. returned the names as strings: use `getAbsoluteTablesRead()` etc. instead (without default database the strings are the same as before).
