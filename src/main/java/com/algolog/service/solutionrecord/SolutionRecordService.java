package com.algolog.service.solutionrecord;

import com.algolog.domain.problem.Problem;
import com.algolog.domain.solutionrecord.SolutionRecord;
import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.domain.solutionrecord.SolutionRecordChanged.Snapshot;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import com.algolog.domain.user.User;
import com.algolog.dto.common.PageResponse;
import com.algolog.dto.solutionrecord.MySolutionRecordResponse;
import com.algolog.dto.solutionrecord.SolutionRecordCreateRequest;
import com.algolog.dto.solutionrecord.SolutionRecordDetailResponse;
import com.algolog.dto.solutionrecord.SolutionRecordResponse;
import com.algolog.dto.solutionrecord.SolutionRecordUpdateRequest;
import com.algolog.dto.solutionrecord.SolutionRecordUpdateResponse;
import com.algolog.global.exception.BusinessException;
import com.algolog.global.exception.ErrorCode;
import com.algolog.repository.counterexample.CounterExampleRepository;
import com.algolog.repository.problem.ProblemRepository;
import com.algolog.repository.solutionrecord.SolutionRecordRepository;
import com.algolog.repository.solutionrecord.SolutionRecordSpecs;
import com.algolog.repository.user.UserRepository;
import com.algolog.service.problemstats.SolutionRecordEventPublisher;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SolutionRecordService {

    private final SolutionRecordRepository solutionRecordRepository;
    private final ProblemRepository problemRepository;
    private final UserRepository userRepository;
    private final CounterExampleRepository counterExampleRepository;
    private final PublicRecordCounter publicRecordCounter;
    private final SolutionRecordEventPublisher eventPublisher;

    @Transactional
    public SolutionRecordResponse create(Long authorId, SolutionRecordCreateRequest request) {
        User author = getUser(authorId);
        Problem problem = problemRepository.findById(request.problemId())
            .orElseThrow(() -> new BusinessException(ErrorCode.PROBLEM_NOT_FOUND));

        SolutionRecord solutionRecord = SolutionRecord.builder()
            .author(author)
            .problem(problem)
            .title(request.title())
            .solutionMemo(request.solutionMemo())
            .mistakeNote(request.mistakeNote())
            .solvingStatus(request.solvingStatus())
            .reviewNeeded(request.reviewNeeded())
            .visibility(request.visibility())
            .build();

        SolutionRecord saved = solutionRecordRepository.save(solutionRecord);
        eventPublisher.publish(SolutionRecordChanged.of(saved, null, Snapshot.of(saved)));
        return SolutionRecordResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<MySolutionRecordResponse> searchMine(
        Long authorId,
        String platform,
        String difficulty,
        SolvingStatus solvingStatus,
        Boolean reviewNeeded,
        Pageable pageable
    ) {
        getUser(authorId);
        return PageResponse.from(solutionRecordRepository.findAll(
            SolutionRecordSpecs.matching(
                authorId, null, null, normalize(platform), normalize(difficulty), solvingStatus, reviewNeeded),
            pageable
        ).map(MySolutionRecordResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<MySolutionRecordResponse> searchPublic(
        String platform,
        String difficulty,
        SolvingStatus solvingStatus,
        Boolean reviewNeeded,
        Pageable pageable
    ) {
        String platformFilter = normalize(platform);
        String difficultyFilter = normalize(difficulty);

        // 목록은 요청마다 DB 에서 읽고, 총 건수만 캐시에서 읽는다.
        List<SolutionRecord> content = solutionRecordRepository.findPageWithoutCount(
            SolutionRecordSpecs.matching(
                null, Visibility.PUBLIC, null, platformFilter, difficultyFilter, solvingStatus, reviewNeeded),
            pageable
        );
        long total = publicRecordCounter.count(platformFilter, difficultyFilter, solvingStatus, reviewNeeded);

        return PageResponse.from(new PageImpl<>(content, pageable, total).map(MySolutionRecordResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<MySolutionRecordResponse> getPublicByProblemId(
        Long problemId,
        Pageable pageable
    ) {
        if (!problemRepository.existsById(problemId)) {
            throw new BusinessException(ErrorCode.PROBLEM_NOT_FOUND);
        }

        return PageResponse.from(solutionRecordRepository.findAll(
            SolutionRecordSpecs.matching(null, Visibility.PUBLIC, problemId, null, null, null, null),
            pageable
        ).map(MySolutionRecordResponse::from));
    }

    @Transactional(readOnly = true)
    public SolutionRecordDetailResponse getById(Long currentUserId, Long solutionRecordId) {
        SolutionRecord solutionRecord = getSolutionRecord(solutionRecordId);
        validateReadable(currentUserId, solutionRecord);
        return SolutionRecordDetailResponse.from(solutionRecord);
    }

    @Transactional
    public SolutionRecordUpdateResponse update(
        Long currentUserId,
        Long solutionRecordId,
        SolutionRecordUpdateRequest request
    ) {
        SolutionRecord solutionRecord = getSolutionRecord(solutionRecordId);
        validateAuthor(currentUserId, solutionRecord);
        Snapshot before = Snapshot.of(solutionRecord);

        solutionRecord.update(
            request.title(),
            request.solutionMemo(),
            request.mistakeNote(),
            request.solvingStatus(),
            request.reviewNeeded(),
            request.visibility()
        );

        Snapshot after = Snapshot.of(solutionRecord);
        if (!after.equals(before)) {
            eventPublisher.publish(SolutionRecordChanged.of(solutionRecord, before, after));
        }
        return SolutionRecordUpdateResponse.from(solutionRecord);
    }

    @Transactional
    public void delete(Long currentUserId, Long solutionRecordId) {
        SolutionRecord solutionRecord = getSolutionRecord(solutionRecordId);
        validateAuthor(currentUserId, solutionRecord);
        counterExampleRepository.deleteAllBySolutionRecordId(solutionRecordId);
        solutionRecordRepository.delete(solutionRecord);
        eventPublisher.publish(SolutionRecordChanged.of(solutionRecord, Snapshot.of(solutionRecord), null));
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    private SolutionRecord getSolutionRecord(Long solutionRecordId) {
        return solutionRecordRepository.findById(solutionRecordId)
            .orElseThrow(() -> new BusinessException(ErrorCode.SOLUTION_RECORD_NOT_FOUND));
    }

    private void validateAuthor(Long currentUserId, SolutionRecord solutionRecord) {
        if (!solutionRecord.getAuthor().getId().equals(currentUserId)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
    }

    private void validateReadable(Long currentUserId, SolutionRecord solutionRecord) {
        if (solutionRecord.getVisibility() == Visibility.PUBLIC) {
            return;
        }
        validateAuthor(currentUserId, solutionRecord);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
