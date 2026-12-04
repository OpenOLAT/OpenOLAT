-- MCP server
create table o_mcp_profile (
   id bigserial,
   creationdate timestamp not null,
   lastmodified timestamp not null,
   m_identifier varchar(64) not null,
   m_name varchar(255) not null,
   m_description text,
   m_enabled bool default false not null,
   m_type varchar(16) not null,
   m_tools text,
   m_org_roles varchar(1024),
   m_ratelimit_rpm int4,
   primary key (id)
);

create table o_mcp_profile_to_identity (
   id bigserial,
   creationdate timestamp not null,
   fk_profile int8 not null,
   fk_identity int8 not null,
   primary key (id)
);

create table o_mcp_profile_to_organisation (
   id bigserial,
   creationdate timestamp not null,
   fk_profile int8 not null,
   fk_organisation int8 not null,
   primary key (id)
);

create unique index idx_mcp_profile_ident_idx on o_mcp_profile (m_identifier);
alter table o_mcp_profile_to_identity add constraint mcp_prof_to_id_prof_idx foreign key (fk_profile) references o_mcp_profile (id);
create index idx_mcp_prof_to_id_prof_idx on o_mcp_profile_to_identity (fk_profile);
alter table o_mcp_profile_to_identity add constraint mcp_prof_to_id_ident_idx foreign key (fk_identity) references o_bs_identity (id);
create index idx_mcp_prof_to_id_ident_idx on o_mcp_profile_to_identity (fk_identity);
create unique index idx_mcp_prof_to_id_uniq_idx on o_mcp_profile_to_identity (fk_profile, fk_identity);
alter table o_mcp_profile_to_organisation add constraint mcp_prof_to_org_prof_idx foreign key (fk_profile) references o_mcp_profile (id);
create index idx_mcp_prof_to_org_prof_idx on o_mcp_profile_to_organisation (fk_profile);
alter table o_mcp_profile_to_organisation add constraint mcp_prof_to_org_org_idx foreign key (fk_organisation) references o_org_organisation (id);
create index idx_mcp_prof_to_org_org_idx on o_mcp_profile_to_organisation (fk_organisation);
create unique index idx_mcp_prof_to_org_uniq_idx on o_mcp_profile_to_organisation (fk_profile, fk_organisation);

-- User course infos
alter table o_as_user_course_infos add column activity float8 default 0;
alter table o_as_user_course_infos drop column timespend;

-- Curriculum
alter table o_cur_curriculum add column c_color varchar(50);

-- Topic broker
alter table o_tb_topic add column t_execution_type varchar(16) default 'period' not null;

create table o_tb_topic_date (
   id bigserial,
   creationdate timestamp not null,
   lastmodified timestamp not null,
   d_start timestamp,
   d_end timestamp,
   d_location varchar(255),
   d_description varchar(1024),
   fk_topic int8 not null,
   primary key (id)
);

create index idx_tbtopicdate_to_topic_idx on o_tb_topic_date (fk_topic);
alter table o_tb_topic_date add constraint tbtopicdate_topic_idx foreign key (fk_topic) references o_tb_topic (id);

-- User last modified
alter table o_user add column lastmodified timestamp;
update o_user set lastmodified = coalesce(creationdate, current_timestamp) where lastmodified is null;
alter table o_user alter column lastmodified set not null;
create index idx_user_lastmod_idx on o_user (lastmodified);

-- Quality management: course generator without start trigger "Daily"
update o_qual_generator set q_type='course-daily-removed', q_enabled=false where q_type='course-provider' and id in (select fk_generator from o_qual_generator_config where q_identifier='trigger.type' and q_value='trigger.daily');

-- Export
alter table o_ex_export_metadata add column e_url varchar(2048);
