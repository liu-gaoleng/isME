package com.personalsite.service;

import com.personalsite.entity.DailyQuestion;
import com.personalsite.entity.DailyQuestionAssignment;
import com.personalsite.entity.QuestionAnswer;
import com.personalsite.exception.BusinessException;
import com.personalsite.repository.DailyQuestionAssignmentRepository;
import com.personalsite.repository.DailyQuestionRepository;
import com.personalsite.repository.QuestionAnswerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DailyQuestionServiceTest {
    @Mock DailyQuestionRepository questions;
    @Mock QuestionAnswerRepository answers;
    @Mock DailyQuestionAssignmentRepository assignments;
    final LocalDate day = LocalDate.of(2026, 12, 7);
    final Map<LocalDate, DailyQuestionAssignment> shown = new HashMap<>();
    final Map<LocalDate, QuestionAnswer> saved = new HashMap<>();
    final List<DailyQuestion> pool = new ArrayList<>();

    @BeforeEach
    void setup() {
        for (long id = 1; id <= 3; id++) pool.add(question(id, "题目" + id));
        lenient().when(questions.findAllForAssignment()).thenAnswer(inv -> new ArrayList<>(pool));
        lenient().when(answers.findByAnsweredOn(any())).thenAnswer(inv -> Optional.ofNullable(saved.get(inv.getArgument(0))));
        lenient().when(answers.findAllQuestionIds()).thenAnswer(inv -> saved.values().stream().map(QuestionAnswer::getQuestionId).toList());
        lenient().when(assignments.findById(any())).thenAnswer(inv -> Optional.ofNullable(shown.get(inv.getArgument(0))));
        lenient().when(assignments.findShownQuestionIds()).thenAnswer(inv -> shown.values().stream().map(DailyQuestionAssignment::getQuestionId).toList());
        lenient().when(assignments.saveAndFlush(any())).thenAnswer(inv -> {
            DailyQuestionAssignment a = inv.getArgument(0);
            shown.put(a.getShownOn(), a);
            return a;
        });
        lenient().when(answers.save(any())).thenAnswer(inv -> {
            QuestionAnswer a = inv.getArgument(0);
            saved.put(a.getAnsweredOn(), a);
            return a;
        });
    }

    private DailyQuestion question(long id, String text) {
        DailyQuestion q = new DailyQuestion();
        q.setId(id);
        q.setOrderIndex((int) id);
        q.setText(text);
        return q;
    }

    private DailyQuestionService on(LocalDate date) {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        return new DailyQuestionService(questions, answers, assignments,
                Clock.fixed(date.atTime(12, 0).atZone(zone).toInstant(), zone));
    }

    @Test
    void viewedButUnansweredQuestionsNeverRepeatAcrossDays() {
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 3; i++) ids.add(on(day.plusDays(i)).getToday().getQuestionId());
        assertThat(ids).hasSize(3);
        assertThat(saved).isEmpty();
        assertThat(shown).hasSize(3);
        assertThatThrownBy(() -> on(day.plusDays(3)).getToday())
                .isInstanceOf(BusinessException.class).hasMessageContaining("不会自动重复旧题");
    }

    @Test
    void refreshAndNewQuestionsDoNotChangeTodaysAssignment() {
        var first = on(day).getToday();
        pool.add(question(4, "新题"));
        assertThat(on(day).getToday().getQuestionId()).isEqualTo(first.getQuestionId());
        verify(assignments, times(1)).saveAndFlush(any());
    }

    @Test
    void identicalTextUnderDifferentIdsIsNotShownAgain() {
        var first = on(day).getToday();
        pool.add(question(4, first.getText()));
        for (int i = 1; i < 3; i++) assertThat(on(day.plusDays(i)).getToday().getText()).isNotEqualTo(first.getText());
        assertThatThrownBy(() -> on(day.plusDays(3)).getToday()).isInstanceOf(BusinessException.class);
    }

    @Test
    void archivedQuestionStillDisplaysExistingAnswerAndCanBeEdited() {
        pool.forEach(q -> q.setActive(false));
        QuestionAnswer old = new QuestionAnswer();
        old.setQuestionId(1L);
        old.setAnsweredOn(day);
        old.setAnswerText("原回答");
        saved.put(day, old);
        assertThat(on(day).getToday().getAnswer()).isEqualTo("原回答");
        assertThat(on(day).answerToday("修改后的回答", 1L, day).getQuestionId()).isEqualTo(1L);
        assertThat(saved.get(day).getAnswerText()).isEqualTo("修改后的回答");
        verify(assignments, never()).saveAndFlush(any());
    }

    @Test
    void archivedQuestionsAndHistoricalAnswersAreExcludedFromNewDraw() {
        pool.get(0).setActive(false);
        QuestionAnswer old = new QuestionAnswer();
        old.setQuestionId(2L);
        saved.put(day.minusDays(1), old);
        assertThat(on(day).getToday().getQuestionId()).isEqualTo(3L);
    }

    @Test
    void submissionStaysBoundToDisplayedQuestion() {
        var first = on(day).getToday();
        var result = on(day).answerToday("  我的回答  ", first.getQuestionId(), day);
        assertThat(result.isAnswered()).isTrue();
        assertThat(result.getAnswer()).isEqualTo("我的回答");
        assertThat(result.getQuestionId()).isEqualTo(first.getQuestionId());
        assertThat(on(day).getToday().getQuestionId()).isEqualTo(first.getQuestionId());
    }

    @Test
    void oldTabCannotSubmitToAnotherDayOrQuestion() {
        var first = on(day).getToday();
        assertThatThrownBy(() -> on(day.plusDays(1)).answerToday("草稿", first.getQuestionId(), day))
                .hasMessageContaining("日期已变化");
        assertThatThrownBy(() -> on(day).answerToday("草稿", 999L, day))
                .hasMessageContaining("页面不一致");
        assertThatThrownBy(() -> on(day).answerToday("草稿", null, null))
                .hasMessageContaining("页面版本过旧");
        assertThat(saved).isEmpty();
    }

    @Test
    void dateUsesShanghaiDayAtUtcBoundary() {
        var service = new DailyQuestionService(questions, answers, assignments,
                Clock.fixed(Instant.parse("2026-12-06T16:05:00Z"), ZoneId.of("Asia/Shanghai")));
        assertThat(service.getToday().getDate()).isEqualTo(day);
    }

    @Test
    void historyRetainsArchivedQuestionText() {
        pool.get(0).setActive(false);
        QuestionAnswer old = new QuestionAnswer();
        old.setQuestionId(1L);
        old.setAnsweredOn(day.minusDays(10));
        old.setAnswerText("过去的回答");
        when(questions.findAll()).thenReturn(pool);
        when(answers.findAllByOrderByAnsweredOnDesc()).thenReturn(List.of(old));
        var history = on(day).getAnswers();
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getQuestionText()).isEqualTo("题目1");
        assertThat(history.get(0).getAnswerText()).isEqualTo("过去的回答");
    }
}
