# tAnalyseTalendJobsContext

Collects the values of context variables for the analysis of [tAnalyseTalendJobs](tAnalyseTalendJobs.md).
Use it when host, database or table names of a job come from context variables whose values are set at runtime
from outside the job (e.g. tasks of the Talend Management Console, a database table).

The component ends a flow with one row per context variable. tAnalyseTalendJobs reads the collected values when
*Use context values of a tAnalyseTalendJobsContext* is checked and this component is selected. It must run before
tAnalyseTalendJobs, e.g. in a subjob connected by OnSubjobOk. Every run of the subjob starts with no values,
so in a loop every iteration has only the values of its own rows.

## Basic settings

| Parameter | Description |
|---|---|
| Schema | The schema of the incoming flow. |
| Column with the name of the context variable | Column of the incoming flow with the name of the variable (as in the job, e.g. `ora_host`). Rows without name are skipped. |
| Column with the value of the context variable | Column with the value, as at runtime without quotes (like tContextLoad). Empty: the value of the job is kept. Other types than String are converted with `String.valueOf`. |

A name that comes twice: the last value wins.

Both columns must be selected and the component needs an input flow. Otherwise the job stops when the component starts,
with a message naming what is missing (e.g. `tAnalyseTalendJobsContext_1: no column with the name of the context variable selected`):
without them no value would be collected and tAnalyseTalendJobs would analyse with the job's own values without notice.

## Return values

| Name | Description |
|---|---|
| NB_LINE | Number of rows with a name. |
