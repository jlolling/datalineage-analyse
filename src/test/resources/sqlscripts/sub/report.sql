merge into mart.sales t using (select id, amount from dwh.orders) s on t.id = s.id
when matched then update set t.amount = s.amount;
