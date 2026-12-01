package com.typenull.pingdom.translation.application;

import com.typenull.pingdom.community.domain.CommunityPost;
import com.typenull.pingdom.community.domain.CommunityPostComment;
import com.typenull.pingdom.community.infrastructure.persistence.CommunityPostCommentRepository;
import com.typenull.pingdom.community.infrastructure.persistence.CommunityPostRepository;
import com.typenull.pingdom.place.domain.place.core.MapPlace;
import com.typenull.pingdom.place.domain.place.operating.PlaceOperatingStatus;
import com.typenull.pingdom.place.domain.review.PlaceReview;
import com.typenull.pingdom.place.domain.review.PlaceReviewVisibilityStatus;
import com.typenull.pingdom.place.infrastructure.persistence.place.MapPlaceRepository;
import com.typenull.pingdom.place.infrastructure.persistence.place.PlaceReviewRepository;
import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 요청자가 기존 조회 API로 볼 수 있는 원문만 반환. 조회할 수 없는 항목은 결과 Map에 포함하지 않음.
 *
 * <ul>
 *     <li>게시글: 삭제되지 않았고 공개 상태이거나 요청자 본인이 작성한 글</li>
 *     <li>댓글: 숨김되지 않았고 공개 게시글에 속하며, 답글이면 부모 댓글도 숨김되지 않음</li>
 *     <li>장소: 탐색 노출 중이며 영구 폐업이 아닌 장소(관광객 장소 카드와 같은 기준)</li>
 *     <li>장소 리뷰: 공개(VISIBLE) 리뷰, 또는 요청자 본인의 숨김(HIDDEN) 리뷰(장소 리뷰 목록·내 리뷰 목록과 같은 기준).
 *     삭제 리뷰는 제외</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class TranslationSourceResolver {

    private final CommunityPostRepository communityPostRepository;
    private final CommunityPostCommentRepository communityPostCommentRepository;
    private final MapPlaceRepository mapPlaceRepository;
    private final PlaceReviewRepository placeReviewRepository;

    @Transactional(readOnly = true)
    public Map<TranslationTarget, TranslationSource> resolve(long requesterId, Collection<TranslationTarget> targets) {
        Map<TranslationTarget, TranslationSource> sources = new HashMap<>();
        Map<Long, CommunityPost> posts = loadPosts(requesterId, idsOf(targets, TranslationContentType.POST));
        Map<Long, CommunityPostComment> comments = loadComments(idsOf(targets, TranslationContentType.COMMENT));
        Map<Long, MapPlace> places = loadPlaces(idsOf(targets, TranslationContentType.PLACE));
        Map<Long, PlaceReview> reviews = loadReviews(requesterId, idsOf(targets, TranslationContentType.PLACE_REVIEW));

        for (TranslationTarget target : targets) {
            TranslationSource source = switch (target.contentType()) {
                case POST -> postSource(posts.get(target.contentId()), target.field());
                case COMMENT -> commentSource(comments.get(target.contentId()), target.field());
                case PLACE -> placeSource(places.get(target.contentId()), target.field());
                case PLACE_REVIEW -> reviewSource(reviews.get(target.contentId()), target.field());
            };
            if (source != null) {
                sources.put(target, source);
            }
        }
        return sources;
    }

    private Set<Long> idsOf(Collection<TranslationTarget> targets, TranslationContentType type) {
        return targets.stream()
                .filter(target -> target.contentType() == type)
                .map(TranslationTarget::contentId)
                .collect(Collectors.toSet());
    }

    private Map<Long, CommunityPost> loadPosts(long requesterId, Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return communityPostRepository.findAllById(ids).stream()
                .filter(post -> isViewablePost(post, requesterId))
                .collect(Collectors.toMap(CommunityPost::getId, Function.identity()));
    }

    private boolean isViewablePost(CommunityPost post, long requesterId) {
        if (post.isDeleted()) {
            return false;
        }
        // 숨김 글은 본인 글 목록에서만 계속 조회된다.
        return !post.isHidden() || Objects.equals(post.getUserId(), requesterId);
    }

    private Map<Long, CommunityPostComment> loadComments(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<CommunityPostComment> comments = communityPostCommentRepository.findAllById(ids);
        Set<Long> parentIds = comments.stream()
                .map(CommunityPostComment::getParentCommentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> visibleParentIds = parentIds.isEmpty() ? Set.of()
                : communityPostCommentRepository.findAllById(parentIds).stream()
                        .filter(parent -> !parent.isHidden())
                        .map(CommunityPostComment::getId)
                        .collect(Collectors.toSet());
        return comments.stream()
                .filter(comment -> !comment.isHidden())
                .filter(comment -> isPublicPost(comment.getCommunityPost()))
                .filter(comment -> comment.getParentCommentId() == null
                        || visibleParentIds.contains(comment.getParentCommentId()))
                .collect(Collectors.toMap(CommunityPostComment::getId, Function.identity()));
    }

    private boolean isPublicPost(CommunityPost post) {
        return post != null && !post.isHidden() && !post.isDeleted();
    }

    private Map<Long, MapPlace> loadPlaces(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return mapPlaceRepository.findAllById(ids).stream()
                .filter(MapPlace::isVisibleInDiscovery)
                .filter(place -> place.getOperatingStatus() != PlaceOperatingStatus.PERMANENTLY_CLOSED)
                .collect(Collectors.toMap(MapPlace::getId, Function.identity()));
    }

    private Map<Long, PlaceReview> loadReviews(long requesterId, Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return placeReviewRepository.findAllById(ids).stream()
                .filter(review -> isViewableReview(review, requesterId))
                .collect(Collectors.toMap(PlaceReview::getId, Function.identity()));
    }

    private boolean isViewableReview(PlaceReview review, long requesterId) {
        PlaceReviewVisibilityStatus status = review.getVisibilityStatus();
        // 숨김 리뷰는 작성자 본인의 내 리뷰 목록에서만 계속 조회된다.
        return status == PlaceReviewVisibilityStatus.VISIBLE
                || (status == PlaceReviewVisibilityStatus.HIDDEN && Objects.equals(review.getUserId(), requesterId));
    }

    private TranslationSource postSource(CommunityPost post, TranslationField field) {
        if (post == null) {
            return null;
        }
        return switch (field) {
            case TITLE -> TranslationSource.of(post.getTitle());
            case CONTENT -> TranslationSource.of(post.getContent());
            default -> null;
        };
    }

    private TranslationSource commentSource(CommunityPostComment comment, TranslationField field) {
        if (comment == null || field != TranslationField.CONTENT) {
            return null;
        }
        return TranslationSource.of(comment.getContent());
    }

    private TranslationSource reviewSource(PlaceReview review, TranslationField field) {
        if (review == null || field != TranslationField.CONTENT) {
            return null;
        }
        return TranslationSource.of(review.getContent());
    }

    private TranslationSource placeSource(MapPlace place, TranslationField field) {
        if (place == null) {
            return null;
        }
        return switch (field) {
            case NAME -> new TranslationSource(place.getName(), place.getEnglishName());
            case ADDRESS -> TranslationSource.of(place.getAddress());
            case ROAD_ADDRESS -> TranslationSource.of(place.getRoadAddress());
            case JIBUN_ADDRESS -> TranslationSource.of(place.getJibunAddress());
            case DESCRIPTION -> TranslationSource.of(place.getDescription());
            case TOURIST_SUMMARY -> TranslationSource.of(place.getTouristSummary());
            default -> null;
        };
    }
}
