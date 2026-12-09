-- MariaDB and MySQL use different syntax for dropping a CHECK constraint.
SET @drop_banner_motion_check = CONCAT('ALTER TABLE profile_rewards DROP ',
 IF(VERSION() LIKE '%MariaDB%', 'CONSTRAINT ', 'CHECK '), 'ck_reward_banner_motion');
PREPARE banner_motion_update FROM @drop_banner_motion_check;
EXECUTE banner_motion_update;
DEALLOCATE PREPARE banner_motion_update;
ALTER TABLE profile_rewards ADD CONSTRAINT ck_reward_banner_motion
 CHECK (banner_motion IN ('NONE','AURORA','METEORS','WAVES','ACCRETION'));

INSERT INTO profile_rewards
 (id,code,kind,name,rule,required_level,icon,palette,variant,sort_order,banner_motion,cycle_ms)
VALUES
 ('banner-accretion','accretion','BANNER','Disco de acreção','LEVEL',5,'Orbit','COSMOS','PLAIN',320,'ACCRETION',18000);
