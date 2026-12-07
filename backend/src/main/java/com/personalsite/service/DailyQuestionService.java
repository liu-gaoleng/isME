package com.personalsite.service;

import com.personalsite.dto.DailyQuestionTodayDTO;
import com.personalsite.dto.QuestionAnswerDTO;
import com.personalsite.entity.DailyQuestion;
import com.personalsite.entity.DailyQuestionAssignment;
import com.personalsite.entity.QuestionAnswer;
import com.personalsite.exception.BusinessException;
import com.personalsite.repository.DailyQuestionRepository;
import com.personalsite.repository.DailyQuestionAssignmentRepository;
import com.personalsite.repository.QuestionAnswerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.Clock;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DailyQuestionService {
    private final DailyQuestionRepository dailyQuestionRepository;
    private final QuestionAnswerRepository questionAnswerRepository;
    private final DailyQuestionAssignmentRepository assignmentRepository;
    private final Clock clock;

    @Autowired
    public DailyQuestionService(DailyQuestionRepository questions, QuestionAnswerRepository answers,
                                DailyQuestionAssignmentRepository assignments) {
        this(questions, answers, assignments, Clock.system(ZoneId.of("Asia/Shanghai")));
    }

    DailyQuestionService(DailyQuestionRepository questions, QuestionAnswerRepository answers,
                         DailyQuestionAssignmentRepository assignments, Clock clock) {
        this.dailyQuestionRepository = questions;
        this.questionAnswerRepository = answers;
        this.assignmentRepository = assignments;
        this.clock = clock;
    }

    /** 首次展示就落库，刷新和题库扩充不会改变当天题目。日期固定按北京时间。 */
    @Transactional
    public DailyQuestionTodayDTO getToday() {
        LocalDate today = LocalDate.now(clock);
        List<DailyQuestion> all = dailyQuestionRepository.findAllForAssignment();
        QuestionAnswer answer = questionAnswerRepository.findByAnsweredOn(today).orElse(null);
        return view(today, assignedQuestion(today, all, answer), answer);
    }

    private DailyQuestionTodayDTO view(LocalDate today, DailyQuestion question, QuestionAnswer answer) {
        DailyQuestionTodayDTO dto = new DailyQuestionTodayDTO();
        dto.setQuestionId(question.getId());
        dto.setText(question.getText());
        dto.setDate(today);

        if (answer != null) {
            dto.setAnswered(true);
            dto.setAnswer(answer.getAnswerText());
        }
        return dto;
    }

    /** 提交必须对应浏览器实际展示的题目和日期，防止跨日或旧页面答错题。 */
    @Transactional
    public DailyQuestionTodayDTO answerToday(String answerText, Long questionId, LocalDate shownOn) {
        if (answerText == null || answerText.isBlank()) {
            throw new BusinessException("回答不能为空");
        }
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(shownOn) || questionId == null) {
            throw new BusinessException("题目日期已变化或页面版本过旧，请先复制保存草稿，再刷新页面作答");
        }
        List<DailyQuestion> all = dailyQuestionRepository.findAllForAssignment();
        QuestionAnswer answer = questionAnswerRepository.findByAnsweredOn(today).orElse(null);
        DailyQuestion question = assignedQuestion(today, all, answer);
        if (!question.getId().equals(questionId)) {
            throw new BusinessException("当前题目与页面不一致，请先复制保存草稿，再刷新页面作答");
        }
        if (answer == null) {
            answer = new QuestionAnswer();
            answer.setAnsweredOn(today);
            answer.setQuestionId(questionId);
        }
        answer.setAnswerText(answerText.trim());
        questionAnswerRepository.save(answer);

        return view(today, question, answer);
    }

    /** 历史问答时间线（按日期倒序），回显当时的题目文本 */
    public List<QuestionAnswerDTO> getAnswers() {
        Map<Long, String> questionTextById = dailyQuestionRepository.findAll().stream()
                .collect(Collectors.toMap(DailyQuestion::getId, DailyQuestion::getText));

        return questionAnswerRepository.findAllByOrderByAnsweredOnDesc().stream()
                .map(a -> {
                    QuestionAnswerDTO dto = new QuestionAnswerDTO();
                    dto.setDate(a.getAnsweredOn());
                    dto.setQuestionText(questionTextById.getOrDefault(a.getQuestionId(), ""));
                    dto.setAnswerText(a.getAnswerText());
                    return dto;
                })
                .collect(Collectors.toList());
    }

    private DailyQuestion assignedQuestion(LocalDate date, List<DailyQuestion> all, QuestionAnswer answer) {
        // 已答题永远保留原绑定，即使原题已被归档。
        if (answer != null) {
            return requireQuestion(all, answer.getQuestionId());
        }
        var assignment = assignmentRepository.findById(date);
        if (assignment.isPresent()) {
            return requireQuestion(all, assignment.get().getQuestionId());
        }
        var usedIds = new HashSet<>(assignmentRepository.findShownQuestionIds());
        usedIds.addAll(questionAnswerRepository.findAllQuestionIds());
        // 也排除完全相同的题干，防止新增题使用不同 ID 复制旧题。
        var usedTexts = all.stream().filter(q -> usedIds.contains(q.getId()))
                .map(q -> q.getText().strip()).collect(Collectors.toSet());
        List<DailyQuestion> pool = all.stream()
                .filter(DailyQuestion::isActive)
                .filter(q -> !usedIds.contains(q.getId()) && !usedTexts.contains(q.getText().strip()))
                .collect(Collectors.toList());
        if (pool.isEmpty()) {
            throw new BusinessException("新题已全部展示，题库待补充；不会自动重复旧题");
        }
        int index = (int) Math.floorMod(date.toEpochDay(), pool.size());
        DailyQuestion question = pool.get(index);
        DailyQuestionAssignment selected = new DailyQuestionAssignment();
        selected.setShownOn(date);
        selected.setQuestionId(question.getId());
        assignmentRepository.saveAndFlush(selected);
        return question;
    }

    private DailyQuestion requireQuestion(List<DailyQuestion> all, Long id) {
        return all.stream().filter(q -> q.getId().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException("当天题目不存在，请联系管理员"));
    }
}
