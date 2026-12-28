package de.jlo.analyse.sql;

import java.util.ArrayList;
import java.util.List;

import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.statement.update.UpdateSet;
import net.sf.jsqlparser.statement.merge.MergeUpdate;
import net.sf.jsqlparser.statement.merge.MergeOperation;
import net.sf.jsqlparser.statement.merge.MergeInsert;
import net.sf.jsqlparser.statement.merge.MergeDelete;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.create.table.CreateTable;
import net.sf.jsqlparser.statement.create.view.CreateView;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.merge.Merge;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.FromItemVisitor;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectVisitor;
import net.sf.jsqlparser.statement.select.TableFunction;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.statement.truncate.Truncate;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.upsert.Upsert;
import net.sf.jsqlparser.util.TablesNamesFinder;

public class TableAndProcedureNameFinder extends TablesNamesFinder {

	private List<Function> listFunctions = null;
	private List<String> listFunctionSignatures = null;
	private List<String> listTableNamesInput = null;
	private List<String> listTableNamesOutput = null;
	private List<String> listTableNamesCreate = null;
	private Statement currentStatement = null;
    private List<String> otherItemNames = null;
    private List<String> listTempTableNames = null;
	
	@Override
    public void visit(Function function) {
		if (listFunctions.contains(function) == false) {
			listFunctions.add(function);
		}
        ExpressionList<?> exprList = function.getParameters();
        if (exprList != null) {
            visit(exprList);
        }
    }
	
	private void init() {
		listFunctions = new ArrayList<Function>();
		listFunctionSignatures = new ArrayList<>();
		listTableNamesInput = new ArrayList<>();
		listTableNamesOutput = new ArrayList<>();
		listTableNamesCreate = new ArrayList<>();
		currentStatement = null;
	    otherItemNames = new ArrayList<>();
	    listTempTableNames = new ArrayList<>();
	    super.init(false);
	}
	
	/**
	 * Entry method to analyze a Statement
	 * @param statement
	 */
	public void analyse(Statement statement) {
		init();
		statement.accept(this);
		listFunctionSignatures = new ArrayList<String>();
        for (Function f : listFunctions) {
        		listFunctionSignatures.add(f.toString());
        }
	}
	
	@Override
	public void visit(Truncate truncate) {
		currentStatement = truncate;
		super.visit(truncate);
	}
	
	@Override
	public void visit(Select stat) {
		currentStatement = stat;
		super.visit(stat);
	}
	
    @Override
    public void visit(PlainSelect plainSelect) {
	    	currentStatement = plainSelect;
	    	addSelectIntoTable(plainSelect.getIntoTables());
	    	super.visit(plainSelect);
    }

    /**
     * SELECT ... INTO table FROM ... (MSSQL, PostgreSQL) creates and fills the table.
     * Several targets or names starting with @ or : are variables, #name is a MSSQL temporary table.
     */
    private void addSelectIntoTable(List<Table> intoTables) {
    		if (intoTables == null || intoTables.size() != 1) {
    			return;
    		}
    		String name = extractTableName(intoTables.get(0));
    		if (name == null || name.isEmpty() || name.startsWith("@") || name.startsWith(":")) {
    			return;
    		}
    		if (name.startsWith("#")) {
    			if (listTempTableNames.contains(name) == false) {
    				listTempTableNames.add(name);
    			}
    		} else {
    			if (listTableNamesCreate.contains(name) == false) {
    				listTableNamesCreate.add(name);
    			}
    			if (listTableNamesOutput.contains(name) == false) {
    				listTableNamesOutput.add(name);
    			}
    		}
    }

	@Override
	public void visit(CreateTable stat) {
		boolean isTemporaryTable = false;
		List<String> options = stat.getCreateOptionsStrings();
		if (options != null && options.size() > 0) {
			for (String option : options) {
				if (option.toLowerCase().contains("temporary")) {
					isTemporaryTable = true;
				}
			}
		}
		if (isTemporaryTable == false) {
			// we do not collect temporary tables
			currentStatement = stat;
		} else {
			currentStatement = null;
			listTempTableNames.add(extractTableName(stat.getTable()));
		}
		super.visit(stat);
	}
	
	@Override
	public void visit(CreateView stat) {
		currentStatement = stat;
		stat.getView().accept(this);
		stat.getSelect().accept((SelectVisitor) this);
	}
	
	@Override
	public void visit(Insert stat) {
		currentStatement = stat;
		super.visit(stat);
	}

	@Override
	public void visit(Update stat) {
		currentStatement = stat;
		super.visit(stat);
	}

	@Override
	public void visit(Upsert stat) {
		currentStatement = stat;
		super.visit(stat);
	}

	/**
	 * MERGE INTO target USING source: the target is written, the source (table or query) is read.
	 */
	@Override
	public void visit(Merge stat) {
		if (stat.getWithItemsList() != null) {
			for (WithItem withItem : stat.getWithItemsList()) {
				withItem.accept((SelectVisitor) this);
			}
		}
		currentStatement = stat;
		String target = extractTableName(stat.getTable());
		if (listTableNamesOutput.contains(target) == false) {
			listTableNamesOutput.add(target);
		}
		FromItem source = stat.getFromItem();
		if (source instanceof Table) {
			String name = extractTableName((Table) source);
			if (otherItemNames.contains(name.toLowerCase()) == false && listTableNamesInput.contains(name) == false) {
				listTableNamesInput.add(name);
			}
		} else if (source != null) {
			// a query: its tables are read
			source.accept((FromItemVisitor) this);
		}
		// subqueries in the ON condition and the WHEN clauses are read
		visitExpression(stat.getOnCondition());
		if (stat.getOperations() != null) {
			for (MergeOperation op : stat.getOperations()) {
				if (op instanceof MergeUpdate) {
					MergeUpdate u = (MergeUpdate) op;
					visitExpression(u.getAndPredicate());
					if (u.getUpdateSets() != null) {
						for (UpdateSet set : u.getUpdateSets()) {
							visitExpression(set.getValues());
						}
					}
					visitExpression(u.getWhereCondition());
					visitExpression(u.getDeleteWhereCondition());
				} else if (op instanceof MergeInsert) {
					MergeInsert i = (MergeInsert) op;
					visitExpression(i.getAndPredicate());
					visitExpression(i.getValues());
					visitExpression(i.getWhereCondition());
				} else if (op instanceof MergeDelete) {
					visitExpression(((MergeDelete) op).getAndPredicate());
				}
			}
		}
	}

	private void visitExpression(Expression e) {
		if (e != null) {
			e.accept(this);
		}
	}

	@Override
	public void visit(Delete stat) {
		currentStatement = stat;
		super.visit(stat);
	}

    @Override
    public void visit(WithItem withItem) {
        otherItemNames.add(withItem.getAlias().getName().toLowerCase());
        withItem.getSelect().accept((SelectVisitor) this);
    }

    @Override
    public void visit(Table table) {
        String tableWholeName = extractTableName(table);
        if (tableWholeName.equalsIgnoreCase("dual") == false) { // ignore dummy table
            if (currentStatement instanceof Select) {
                if (!otherItemNames.contains(tableWholeName.toLowerCase()) && !listTableNamesInput.contains(tableWholeName)) {
                		listTableNamesInput.add(tableWholeName);
                }
            } else if (currentStatement instanceof CreateTable || currentStatement instanceof CreateView) {
                if (!listTableNamesCreate.contains(tableWholeName)) {
                		listTableNamesCreate.add(tableWholeName);
                }
            } else if (currentStatement instanceof Insert || 
            		currentStatement instanceof Update || 
            		currentStatement instanceof Upsert || 
            		currentStatement instanceof Truncate || 
            		currentStatement instanceof Delete) {
                if (!otherItemNames.contains(tableWholeName.toLowerCase()) && !listTableNamesOutput.contains(tableWholeName)) {
                		listTableNamesOutput.add(tableWholeName);
                }
            }
        }
    }
    
    @Override
    public void visit(TableFunction valuesList) {
    	Function function = valuesList.getFunction();
		if (function != null && listFunctions.contains(function) == false) {
			listFunctions.add(function);
		}
    }
    
	public List<String> getListTableNamesInput() {
		return listTableNamesInput;
	}

	public List<String> getListTableNamesOutput() {
		return listTableNamesOutput;
	}

	public List<String> getListTableNamesCreate() {
		return listTableNamesCreate;
	}

	public List<String> getListTableNamesTemp() {
		return listTempTableNames;
	}

	public List<String> getListFunctionSignatures() {
		return listFunctionSignatures;
	}
	
}