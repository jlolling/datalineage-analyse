-- load the orders
insert into dwh.orders (id, amount)
select o.id, o.amount from stage.orders o join customers c on c.id = o.cid;

create table archive.dbo.orders_2025 as select * from dwh.orders where year = 2025;
