package de.jlo.analyse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class TestDatabaseTable {

	@Test
	public void testEqualsIgnoresCase() {
		DatabaseTable t1 = new DatabaseTable("OraHost1", "orcl", "scott.emp");
		DatabaseTable t2 = new DatabaseTable("orahost1", "ORCL", "SCOTT.EMP");
		assertEquals(t1, t2);
		assertEquals(t1.hashCode(), t2.hashCode());
		Set<DatabaseTable> set = new HashSet<>();
		set.add(t1);
		set.add(t2);
		assertEquals(1, set.size());
	}

	@Test
	public void testLowerCase() {
		DatabaseTable t = new DatabaseTable("OraHost1", "ORCL", "SCOTT.Emp");
		assertEquals("orahost1", t.getDatabaseHost());
		assertEquals("orcl", t.getDatabaseName());
		assertEquals("scott.emp", t.getTableName());
		assertEquals("orahost1/orcl:scott.emp", t.toString());
		assertEquals("host1:erp.public.orders", new DatabaseTable("HOST1:ERP.public.Orders").toString());
	}

	@Test
	public void testDifferentTables() {
		assertNotEquals(new DatabaseTable("h", "db1", "s.t"), new DatabaseTable("h", "db2", "s.t"));
		assertNotEquals(new DatabaseTable("h", null, "s.t"), new DatabaseTable("h", "db", "s.t"));
		assertNotEquals(new DatabaseTable(null, "db", "s.t"), new DatabaseTable("h", "db", "s.t"));
	}

}
