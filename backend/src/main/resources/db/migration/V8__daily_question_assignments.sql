-- 展示时即锁定当天题目；不再仅靠回答记录排重。
CREATE TABLE daily_question_assignments (
    shown_on DATE PRIMARY KEY,
    question_id BIGINT NOT NULL,
    KEY idx_daily_question_assignments_question_id (question_id),
    CONSTRAINT fk_daily_assignment_question FOREIGN KEY (question_id) REFERENCES daily_questions(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 旧系统只记录了已回答题目，这部分可以可靠回填。
INSERT INTO daily_question_assignments (shown_on, question_id)
SELECT answered_on, question_id FROM question_answers;

ALTER TABLE daily_questions ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
