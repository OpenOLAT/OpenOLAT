-- Projects: relevance
alter table o_proj_project_user_info add column p_activity float8 default 0;
alter table o_proj_project_user_info add column p_visit int4 default 0;

delete from o_proj_project_user_info where id in (
	select id from (
		select id, row_number() over (partition by fk_project, fk_identity
			order by p_last_visit_date desc nulls last, id desc) as rn
		from o_proj_project_user_info) dup
	where dup.rn > 1);
create unique index idx_pui_project_ident_idx on o_proj_project_user_info (fk_project, fk_identity);

create index idx_activity_proj_date_idx on o_proj_activity (fk_project, creationdate);
