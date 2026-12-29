# tAnalyseTalendJobs

Analyses all jobs of a Talend or Talaxie project and delivers the data lineage in two output flows:
the tables every job reads, writes, creates and drops (TABLES), and the jobs every job calls with tRunJob (JOB_CHAIN).

The component reads the project folder directly, Talend Studio is not needed.
Each job is analysed in its latest version.

The project (all jobs and database connections) is read only once per Java process. Further runs of the component
(in a loop, in other job instances started by tRunJob in the same process, also in parallel) use the same project.
The project folder is the key (the same folder written in another way is the same project).
Changes in the project folder during the run are not seen.

## Basic settings

| Parameter | Description |
|---|---|
| Project folder | The folder of the project, the one containing `talend.project` (e.g. `<workspace>/MY_PROJECT`). |
| Job name | Only the job with exactly this name is analysed (case ignored). Empty: all jobs. |
| Context names | Context values in the jobs (host, database, table names in context variables) are taken from these contexts. Several names comma separated, the first one a job has is used. Default `"Default"`. |
| Use context values of a tAnalyseTalendJobsContext | Checked: the context values collected by the selected [tAnalyseTalendJobsContext](tAnalyseTalendJobsContext.md) replace the values of the job's context (see below). The tAnalyseTalendJobsContext must have run before, e.g. in a subjob connected by OnSubjobOk. |
| Die on error | Checked (default): a job that cannot be analysed stops the component. Unchecked: the job is skipped, the error is in `ERROR_MESSAGE` and counted in `NB_ERRORS`. |

## Advanced settings

| Parameter | Description |
|---|---|
| Job name filter | Regular expression, only jobs whose name contains a match are analysed. Empty: all jobs. Together with Job name a job must match both. If Job name or Job name filter is set and no job matches, the component stops with an error (also without Die on error): a filter that finds nothing is a mistake in the settings. |

## Context values from outside

The values of context variables used for host, database and table names often do not come from the job, but from an
outside source at runtime (e.g. the tasks of the Talend Management Console, a database table, a properties file).
To analyse a job with these values:

1. A flow with one row per context variable (name and value) ends in a tAnalyseTalendJobsContext.
2. In the next subjob (OnSubjobOk), tAnalyseTalendJobs with Job name set and *Use context values of a tAnalyseTalendJobsContext* checked.

The values replace the values of the job's context (from Context names). An empty value keeps the value of the job.
The flow may contain more variables than the job has (e.g. analysing all jobs with one set of values):
a value counts only where the job uses its variable, the others are ignored without error.
Values are given as at runtime, without quotes (like tContextLoad). They are used only for this analysis:
the shared project is not changed, the next analysis gets the job's own context again.

Example: going through the tasks of the Talend Management Console:

```
tRESTClient (tasks) --row--> tFlowToIterate --iterate--> tJava (nothing)
                                                           |
                                                       OnSubjobOk
                                                           |
                       tDBInput (context of the task) --row--> tAnalyseTalendJobsContext
                                                           |
                                                       OnSubjobOk
                                                           |
                                 tAnalyseTalendJobs --TABLES--> tDBOutput
```

Usually the inner part is a child job called by tRunJob per task (job name and task id as context of the child job):
the project is still read only once.
### Child jobs

With Job name and context values the jobs called by tRunJob are analysed too, with the context they get at runtime,
and so on for their child jobs. Their rows have the name of the child job in JOB_NAME, their calls are in JOB_CHAIN.
The context of a child job is built like tRunJob does it:

1. the context of the child job selected in tRunJob (with *Use dynamic context* its expression),
2. with *Transmit whole context* the values of all context variables of the calling job (with the task values),
3. the rows of *Context Param*: an expression of string literals, numbers, `context.x` and `jobName` joined with `+`
   is evaluated with the context of the calling job (e.g. `"dwh_" + context.env`).
   Typically many values are filled in the calling job only at runtime (`globalMap`, a flow column like `row1.name`,
   a method call). Such a value is not known: the child job gets the expression as written, not the value of its own context.
   Table names using it are delivered as written (a flow column in brackets, e.g. `(row1.target)`, so that it is not
   taken as `schema.table`), `globalMap` in SQL becomes `XXX` (e.g. `xxx.child2_t`), LOCATION, DATABASE and SCHEMA
   show the expression.

A job calling a job already in the call path (recursion) does not analyse it again. A job called twice with the same
context is analysed once. A child job not in the project (e.g. a dynamic job) is skipped with a warning in the log.
If a child job cannot be analysed, the whole job fails (see Die on error).

Without context values or without Job name the child jobs are not followed: every job is analysed with its own context
and JOB_CHAIN lists only the direct calls of each analysed job.

## Output flows

Both flows are optional. Every row of one flow is independent of the row of the other flow delivered at the same time.

### TABLES

One row per job, table and kind of use. The schema is fixed (all columns String):

| Column | Length | Nullable | Description |
|---|---|---|---|
| JOB_NAME | 255 | no | The job using the table. |
| DATABASE | 255 | yes | Database name (PostgreSQL, MS SQL Server, DB2, Redshift, Snowflake, MySQL database, SAP system id: System ID of a message server, R3 name of an application server). Null if not known, always null for Oracle and Exasol. |
| SCHEMA | 255 | yes | Schema of the table, null if not known. Always null for MySQL and MariaDB (there the database is the schema, see DATABASE). Oracle: the instance (SID, service name or TNS alias), the Oracle schema of the table is not delivered. |
| TABLE_NAME | 512 | no | Table name without database and schema. A name computed at runtime (e.g. `((String)globalMap.get("name"))`) is delivered as written, SCHEMA is then null. |
| LOCATION | 512 | yes | Host of the database without port (e.g. `orahost1`, Exasol `exa9`, Snowflake account `xy12345.eu-central-1`). Oracle with only a TNS alias (OCI, no host): the TNS alias. Null if not known. Never contains the database. |
| IO_TYPE | 10 | no | `read`, `write`, `create` or `drop`. |

Rules:
- All names are in lower case.
- A table used in several ways by one job gets one row per way, e.g. CREATE TABLE AS SELECT: `create` and `write`. The rows of a job come in the order read, write, create, drop.
- `drop` comes from DROP TABLE in SQL, from renamed tables (ALTER TABLE ... RENAME TO, RENAME TABLE, MSSQL `sp_rename`: old name `drop`, new name `create`) and from the table action drop and create (then the table also gets a `create` row).
- A table without schema in the component or SQL gets the default schema of the connection (PostgreSQL `public`, MS SQL Server `dbo`, DB2 the user …).
- Components without known database type (generic tDB components, tSQLScriptParser): DATABASE is null, everything before the last dot of the name is delivered as SCHEMA, also if it is the database.
- Oracle: two tables with the same name in different Oracle schemas of one instance (`scott.emp`, `hr.emp`) give the same values in SCHEMA and TABLE_NAME.
- A context variable without value in the chosen contexts becomes `placeholder` in table names. Choose the contexts with the parameter Context names (e.g. `"production,Default"`), or give the values with a tAnalyseTalendJobsContext.

Examples:

| Table in the job | Connection | DATABASE | SCHEMA | TABLE_NAME | LOCATION |
|---|---|---|---|---|---|
| `SCOTT.EMP` | Oracle, host orahost1, SID orcl | null | orcl | emp | orahost1 |
| `IMPORT.T_RAW` | Oracle OCI, TNS alias TNS_STAGE | null | tns_stage | t_raw | tns_stage |
| `orders` | PostgreSQL, host pghost, database dwh | dwh | public | orders | pghost |
| `archive.dbo.orders` | MS SQL Server, host sqlhost, database sales | archive | dbo | orders | sqlhost |
| `crm.customers` | MySQL, host mysqlhost, database shop | crm | null | customers | mysqlhost |
| `stage.t1` | Exasol, host exa9 | null | stage | t1 | exa9 |
| `((String)globalMap.get("t"))` | PostgreSQL, host pghost, database dwh | dwh | null | ((string)globalmap.get(t)) | pghost |

Which components are analysed and how host, database and schema are found is described in the [README](../README.md#host-database-and-schema).

### JOB_CHAIN

The schema is fixed (all columns String):

| Column | Length | Nullable | Description |
|---|---|---|---|
| PARENT_JOB | 255 | no | The job containing the tRunJob. |
| CHILD_JOB | 255 | no | The job called by the tRunJob. |

Only direct calls are delivered. Because every job is analysed, the whole chain is the set of all rows
(parent → child → grandchild …).

## Migration from version 3 and older

Version 4.0 changed the flow TABLES: new column SCHEMA, TABLE_NAME without schema, LOCATION only the host, Oracle with the instance in SCHEMA.
Talaxie and Talend Studio do not update the stored schema of an existing component: delete the component and add it again,
connect the flows again and propagate the schema to the following components. Otherwise the job does not compile (`SCHEMA` missing).

## Return values

| Name | Description |
|---|---|
| NB_JOBS | Number of analysed jobs. |
| TABLES_NB_LINE | Number of rows in the flow TABLES. |
| JOB_CHAIN_NB_LINE | Number of rows in the flow JOB_CHAIN. |
| NB_ERRORS | Number of jobs that could not be analysed (only with Die on error unchecked). |
| ERROR_MESSAGE | The error message(s). |
