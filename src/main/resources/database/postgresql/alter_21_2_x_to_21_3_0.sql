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

-- Communication Trainer
create table o_ctr_run (
   id bigserial,
   creationdate timestamp not null,
   lastmodified timestamp not null,
   c_subident varchar(64) not null,
   c_conversation_id varchar(64) not null,
   c_start timestamp not null,
   c_end timestamp not null,
   c_end_reason varchar(16),
   c_state varchar(16) not null,
   c_medium varchar(16) not null,
   c_attempt bool default false not null,
   c_learner_turns int4 default 0 not null,
   c_coach_access varchar(16) not null,
   c_access_widened_date timestamp,
   c_points decimal,
   c_max_points decimal,
   c_corrected_points decimal,
   c_corrected_date timestamp,
   c_scenario_title varchar(255),
   c_scenario_hash varchar(64),
   c_template_version varchar(32),
   c_evaluation text,
   c_scenario text not null,
   fk_identity int8 not null,
   fk_entry int8 not null,
   fk_access_widened_by int8,
   fk_corrected_by int8,
   primary key (id)
);

create table o_ctr_run_turn (
   id bigserial,
   creationdate timestamp not null,
   c_position int4 not null,
   c_number int4 not null,
   c_speaker varchar(32) not null,
   c_category varchar(32),
   c_uncounted bool default false not null,
   c_subject varchar(255),
   c_text text,
   c_time timestamp,
   c_audio_file varchar(255),
   fk_run int8 not null,
   primary key (id)
);

create unique index idx_ctr_run_conv_idx on o_ctr_run (c_conversation_id);
alter table o_ctr_run add constraint ctr_run_ident_idx foreign key (fk_identity) references o_bs_identity (id);
create index idx_ctr_run_ident_idx on o_ctr_run (fk_identity);
alter table o_ctr_run add constraint ctr_run_entry_idx foreign key (fk_entry) references o_repositoryentry (repositoryentry_id);
create index idx_ctr_run_entry_idx on o_ctr_run (fk_entry, c_subident);
alter table o_ctr_run add constraint ctr_run_widened_idx foreign key (fk_access_widened_by) references o_bs_identity (id);
create index idx_ctr_run_widened_idx on o_ctr_run (fk_access_widened_by);
alter table o_ctr_run add constraint ctr_run_corrected_idx foreign key (fk_corrected_by) references o_bs_identity (id);
create index idx_ctr_run_corrected_idx on o_ctr_run (fk_corrected_by);
alter table o_ctr_run_turn add constraint ctr_run_turn_run_idx foreign key (fk_run) references o_ctr_run (id);
create index idx_ctr_run_turn_run_idx on o_ctr_run_turn (fk_run);
