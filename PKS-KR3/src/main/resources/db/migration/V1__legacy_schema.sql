CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL CHECK (length(trim(name)) > 0),
    email VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email))
);
CREATE TABLE surveys (
    id BIGSERIAL PRIMARY KEY,
    author_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL CHECK (length(trim(title)) > 0),
    description VARCHAR(2000) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','ACTIVE','CLOSED')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE options (
    id BIGSERIAL PRIMARY KEY,
    survey_id BIGINT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
    text VARCHAR(300) NOT NULL CHECK (length(trim(text)) > 0),
    UNIQUE (survey_id, text),
    UNIQUE (survey_id, id)
);
CREATE TABLE votes (
    id BIGSERIAL PRIMARY KEY,
    survey_id BIGINT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    option_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (survey_id, user_id),
    FOREIGN KEY (survey_id, option_id) REFERENCES options(survey_id, id)
);
CREATE INDEX surveys_author_idx ON surveys(author_id);
CREATE INDEX votes_user_idx ON votes(user_id);

INSERT INTO users(name,email) VALUES
('Анна Смирнова','anna@example.org'),('Иван Петров','ivan@example.org'),
('Мария Иванова','maria@example.org'),('Дмитрий Соколов','dmitry@example.org'),
('Елена Орлова','elena@example.org');
INSERT INTO surveys(author_id,title,description,status,created_at) VALUES
(1,'Формат занятий','Какой формат занятий вы предпочитаете?','ACTIVE','2026-09-01 09:00'),
(2,'Язык программирования','Какой язык изучать на факультативе?','ACTIVE','2026-09-02 09:00'),
(3,'Качество столовой','Довольны ли вы качеством питания?','CLOSED','2026-09-03 09:00'),
(4,'Расписание консультаций','Когда удобнее проводить консультации?','DRAFT','2026-09-04 09:00'),
(5,'Спортивный клуб','Хотите ли вы участвовать в спортивном клубе?','ACTIVE','2026-09-05 09:00'),
(1,'Электронная библиотека','Пользуетесь ли вы электронной библиотекой?','CLOSED','2026-09-06 09:00'),
(2,'Студенческий хакатон','Нужен ли осенний хакатон?','DRAFT','2026-09-07 09:00'),
(3,'Качество Wi-Fi','Достаточно ли покрытия Wi-Fi?','ACTIVE','2026-09-08 09:00'),
(4,'Экскурсия в компанию','Интересна ли вам экскурсия в IT-компанию?','DRAFT','2026-09-09 09:00'),
(5,'Обратная связь','Удобна ли текущая система обратной связи?','CLOSED','2026-09-10 09:00');
INSERT INTO options(survey_id,text) VALUES
(1,'Очно'),(1,'Дистанционно'),(1,'Смешанный формат'),
(2,'Java'),(2,'Python'),(2,'C++'),
(3,'Да'),(3,'Нет'),(4,'Утром'),(4,'Вечером'),
(5,'Да'),(5,'Нет'),(6,'Да'),(6,'Нет'),(7,'Да'),(7,'Нет'),
(8,'Да'),(8,'Нет'),(9,'Да'),(9,'Нет'),(10,'Да'),(10,'Нет');
INSERT INTO votes(survey_id,user_id,option_id) VALUES
(1,2,1),(1,3,3),(1,4,3),(2,1,4),(2,5,5),(3,1,7),(3,2,8),
(5,1,11),(6,2,13),(8,2,18),(10,3,21);

-- Run once after 01-schema.sql and 02-seed.sql, including on an existing database.
-- Existing choices and answers become answers to the first question; none are fabricated.

CREATE TABLE questions (
    id BIGSERIAL PRIMARY KEY,
    survey_id BIGINT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 1 AND 5),
    text VARCHAR(2000) NOT NULL CHECK (length(trim(text)) > 0),
    UNIQUE (survey_id, position),
    UNIQUE (survey_id, id)
);
INSERT INTO questions(survey_id,position,text)
SELECT id,1,COALESCE(NULLIF(trim(description),''),title) FROM surveys ORDER BY id;

ALTER TABLE options ADD COLUMN question_id BIGINT;
UPDATE options o SET question_id=q.id FROM questions q WHERE q.survey_id=o.survey_id;
ALTER TABLE options ALTER COLUMN question_id SET NOT NULL;
ALTER TABLE options DROP CONSTRAINT options_survey_id_text_key;
ALTER TABLE options ADD UNIQUE(question_id,text);
ALTER TABLE options ADD UNIQUE(survey_id,question_id,id);
ALTER TABLE options ADD FOREIGN KEY(survey_id,question_id) REFERENCES questions(survey_id,id) ON DELETE CASCADE;

ALTER TABLE votes ADD COLUMN question_id BIGINT;
UPDATE votes v SET question_id=o.question_id FROM options o WHERE o.id=v.option_id;
ALTER TABLE votes ALTER COLUMN question_id SET NOT NULL;
ALTER TABLE votes DROP CONSTRAINT votes_survey_id_user_id_key;
ALTER TABLE votes DROP CONSTRAINT votes_survey_id_option_id_fkey;
ALTER TABLE votes ADD UNIQUE(question_id,user_id);
ALTER TABLE votes ADD FOREIGN KEY(survey_id,question_id,option_id) REFERENCES options(survey_id,question_id,id);

-- Each of the ten existing example surveys receives 1,2,3,4,5 questions respectively.
WITH extra(survey_id,position,text) AS (VALUES
 (2,2,'Какой у вас опыт программирования?'),
 (3,2,'Как часто вы посещаете столовую?'),
 (3,3,'Что для вас важнее при выборе обеда?'),
 (4,2,'Какой формат консультаций удобнее?'),
 (4,3,'Сколько должна длиться консультация?'),
 (4,4,'Как часто нужны консультации?'),
 (5,2,'Какой вид спорта вам интереснее?'),
 (5,3,'Как часто вы готовы тренироваться?'),
 (5,4,'Когда вам удобнее заниматься?'),
 (5,5,'Хотели бы вы участвовать в соревнованиях?'),
 (7,2,'В какой роли вы хотели бы участвовать?'),
 (8,2,'Где чаще возникают проблемы с Wi-Fi?'),
 (8,3,'Для чего вы чаще используете Wi-Fi?'),
 (9,2,'Какое направление работы компании вам интересно?'),
 (9,3,'Какой день удобнее для экскурсии?'),
 (9,4,'Что вы хотели бы увидеть на экскурсии?'),
 (10,2,'Каким каналом обратной связи вы пользуетесь?'),
 (10,3,'Как быстро вы обычно получаете ответ?'),
 (10,4,'Насколько понятны полученные ответы?'),
 (10,5,'Порекомендовали бы вы эту систему другим?')
)
INSERT INTO questions(survey_id,position,text)
SELECT e.* FROM extra e JOIN surveys s ON s.id=e.survey_id ORDER BY e.survey_id,e.position;

WITH choices(survey_id,position,labels) AS (VALUES
 (2,2,ARRAY['Нет опыта','Менее года','Более года']),
 (3,2,ARRAY['Каждый день','Несколько раз в неделю','Редко']),
 (3,3,ARRAY['Цена','Вкус','Разнообразие блюд']),
 (4,2,ARRAY['Очно','Онлайн','Смешанный']),
 (4,3,ARRAY['30 минут','60 минут','90 минут']),
 (4,4,ARRAY['Раз в неделю','Раз в две недели','Перед экзаменом']),
 (5,2,ARRAY['Футбол','Волейбол','Плавание','Лёгкая атлетика']),
 (5,3,ARRAY['Раз в неделю','Два раза в неделю','Три раза и чаще']),
 (5,4,ARRAY['Утром','Днём','Вечером']),
 (5,5,ARRAY['Да','Нет','Пока не знаю']),
 (7,2,ARRAY['Разработчик','Дизайнер','Аналитик']),
 (8,2,ARRAY['В аудиториях','В коридорах','В библиотеке','Проблем нет']),
 (8,3,ARRAY['Учёба','Общение','Видео']),
 (9,2,ARRAY['Разработка','Аналитика','Информационная безопасность']),
 (9,3,ARRAY['Будний день','Суббота','Любой день']),
 (9,4,ARRAY['Рабочие места','Демонстрацию проектов','Встречу со специалистами']),
 (10,2,ARRAY['Электронная почта','Сайт','Мессенджер']),
 (10,3,ARRAY['В тот же день','В течение недели','Дольше недели']),
 (10,4,ARRAY['Полностью понятны','Частично понятны','Непонятны']),
 (10,5,ARRAY['Да','Нет','Затрудняюсь ответить'])
)
INSERT INTO options(survey_id,question_id,text)
SELECT q.survey_id,q.id,label FROM choices c
JOIN questions q ON q.survey_id=c.survey_id AND q.position=c.position
CROSS JOIN LATERAL unnest(c.labels) WITH ORDINALITY AS item(label,n)
ORDER BY q.survey_id,q.position,item.n;

