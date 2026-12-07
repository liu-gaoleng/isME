package com.personalsite.repository;

import com.personalsite.entity.DailyQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface DailyQuestionRepository extends JpaRepository<DailyQuestion, Long> {
    Optional<DailyQuestion> findByOrderIndex(Integer orderIndex);

    List<DailyQuestion> findAllByOrderByOrderIndexAsc();

    // 以固定顺序锁住题库，串行化当天首次选题和提交，避免多个请求分配不同题目。
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM DailyQuestion q ORDER BY q.orderIndex")
    List<DailyQuestion> findAllForAssignment();
}
