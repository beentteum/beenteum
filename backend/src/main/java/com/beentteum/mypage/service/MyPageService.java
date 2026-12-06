package com.beentteum.mypage.service;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.mypage.dto.MyPageResponse;
import com.beentteum.mypage.dto.MyPageResponse.ActivityInsightDto;
import com.beentteum.mypage.dto.MyPageResponse.FavoriteCafeDto;
import com.beentteum.mypage.dto.MyPageResponse.MyReportDto;
import com.beentteum.mypage.dto.MyPageResponse.ProfileDto;
import com.beentteum.mypage.dto.MyPageResponse.SummaryDto;
import com.beentteum.mypage.repository.MyPageRepository;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MyPageService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final MyPageRepository myPageRepository;

    public MyPageService(MyPageRepository myPageRepository) {
        this.myPageRepository = myPageRepository;
    }

    public Long resolveUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String principal = authentication.getName();
        try {
            return Long.parseLong(principal);
        } catch (NumberFormatException ignored) {
            return myPageRepository.findUserIdByEmail(principal)
                    .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        }
    }

    public MyPageResponse getMyPage(Long userId) {
        ProfileDto profile = myPageRepository.findProfileById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        long totalReports = myPageRepository.countReportsByUserId(userId, false);
        long validReports = myPageRepository.countReportsByUserId(userId, true);
        long favoriteCount = myPageRepository.countFavoritesByUserId(userId);
        double validRate = totalReports == 0 ? 0.0 : Math.round((validReports * 1000.0) / totalReports) / 10.0;

        SummaryDto summary = new SummaryDto(totalReports, validReports, favoriteCount, validRate);

        OffsetDateTime lastReportedAt = myPageRepository.findLastReportedAt(userId).orElse(null);
        var topCafe = myPageRepository.findTopReportedCafe(userId).orElse(null);
        String badgeLabel = resolveBadge(validReports);

        ActivityInsightDto insight = new ActivityInsightDto(
                lastReportedAt,
                topCafe != null ? topCafe.cafeName() : null,
                topCafe != null ? topCafe.count() : 0L,
                badgeLabel
        );

        List<MyReportDto> recentReports = myPageRepository.findReportsByUserId(userId, 10);
        List<FavoriteCafeDto> favorites = getMyFavorites(userId);

        return new MyPageResponse(profile, summary, insight, recentReports, favorites);
    }

    public List<MyReportDto> getMyReports(Long userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return myPageRepository.findReportsByUserId(userId, safeLimit);
    }

    public List<FavoriteCafeDto> getMyFavorites(Long userId) {
        ZonedDateTime now = ZonedDateTime.now(KST);
        return myPageRepository.findFavoritesByUserId(userId, now.getDayOfWeek().getValue(), now.getHour());
    }

    @Transactional
    public void addFavorite(Long userId, Long cafeId) {
        if (!myPageRepository.existsActiveCafe(cafeId)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        myPageRepository.addFavorite(userId, cafeId);
    }

    @Transactional
    public void removeFavorite(Long userId, Long cafeId) {
        int deleted = myPageRepository.removeFavorite(userId, cafeId);
        if (deleted == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
    }

    private String resolveBadge(long validReports) {
        if (validReports >= 10) {
            return "빈틈 현장 마스터";
        }
        if (validReports >= 3) {
            return "활발한 제보러";
        }
        if (validReports >= 1) {
            return "첫 제보 완료";
        }
        return "새싹 멤버";
    }
}