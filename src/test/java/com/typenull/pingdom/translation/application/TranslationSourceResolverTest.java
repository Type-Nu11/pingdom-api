package com.typenull.pingdom.translation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.typenull.pingdom.community.domain.CommunityPost;
import com.typenull.pingdom.community.domain.CommunityPostComment;
import com.typenull.pingdom.community.infrastructure.persistence.CommunityPostCommentRepository;
import com.typenull.pingdom.community.infrastructure.persistence.CommunityPostRepository;
import com.typenull.pingdom.place.domain.place.core.MapPlace;
import com.typenull.pingdom.place.domain.place.operating.PlaceOperatingStatus;
import com.typenull.pingdom.place.domain.review.PlaceReview;
import com.typenull.pingdom.place.infrastructure.persistence.place.MapPlaceRepository;
import com.typenull.pingdom.place.infrastructure.persistence.place.PlaceReviewRepository;
import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class TranslationSourceResolverTest {

    private static final long REQUESTER = 7L;
    private static final long OTHER_USER = 8L;

    private final CommunityPostRepository postRepository = mock(CommunityPostRepository.class);
    private final CommunityPostCommentRepository commentRepository = mock(CommunityPostCommentRepository.class);
    private final MapPlaceRepository placeRepository = mock(MapPlaceRepository.class);
    private final PlaceReviewRepository reviewRepository = mock(PlaceReviewRepository.class);
    private final TranslationSourceResolver resolver =
            new TranslationSourceResolver(postRepository, commentRepository, placeRepository, reviewRepository);

    @Test
    void returnsPublicPostsAndOwnHiddenPostButExcludesOthersHiddenAndDeletedPosts() {
        CommunityPost publicPost = post(1L, OTHER_USER, "공개 글");
        CommunityPost ownHidden = post(2L, REQUESTER, "내 숨김 글");
        ownHidden.hide(99L, LocalDateTime.now());
        CommunityPost othersHidden = post(3L, OTHER_USER, "남의 숨김 글");
        othersHidden.hide(99L, LocalDateTime.now());
        CommunityPost deleted = post(4L, REQUESTER, "삭제 글");
        deleted.delete(LocalDateTime.now());
        when(postRepository.findAllById(anyIterable())).thenReturn(List.of(publicPost, ownHidden, othersHidden, deleted));

        Map<TranslationTarget, TranslationSource> sources = resolver.resolve(REQUESTER, List.of(
                postContent(1L), postContent(2L), postContent(3L), postContent(4L), postContent(5L)));

        assertThat(sources).containsOnlyKeys(postContent(1L), postContent(2L));
        assertThat(sources.get(postContent(1L)).text()).isEqualTo("공개 글");
    }

    @Test
    void excludesHiddenCommentsRepliesOfHiddenParentsAndCommentsOnHiddenPosts() {
        CommunityPost publicPost = post(1L, OTHER_USER, "공개 글");
        CommunityPost hiddenPost = post(2L, OTHER_USER, "숨김 글");
        hiddenPost.hide(99L, LocalDateTime.now());
        CommunityPostComment visible = comment(10L, publicPost, "보이는 댓글", null);
        CommunityPostComment hidden = comment(11L, publicPost, "숨김 댓글", null);
        hidden.hide(99L, LocalDateTime.now());
        CommunityPostComment replyOfHidden = comment(12L, publicPost, "숨김 부모의 답글", 11L);
        CommunityPostComment onHiddenPost = comment(13L, hiddenPost, "숨김 글의 댓글", null);
        when(commentRepository.findAllById(anyIterable()))
                .thenReturn(List.of(visible, hidden, replyOfHidden, onHiddenPost))
                .thenReturn(List.of(hidden));

        Map<TranslationTarget, TranslationSource> sources = resolver.resolve(REQUESTER, List.of(
                commentContent(10L), commentContent(11L), commentContent(12L), commentContent(13L)));

        assertThat(sources).containsOnlyKeys(commentContent(10L));
    }

    @Test
    void returnsVisibleReviewsAndOwnHiddenReviewButExcludesOthersHiddenAndDeletedReviews() {
        PlaceReview visible = review(20L, OTHER_USER, "분위기 좋은 카페");
        PlaceReview ownHidden = review(21L, REQUESTER, "내 숨김 리뷰");
        ownHidden.hide(LocalDateTime.now());
        PlaceReview othersHidden = review(22L, OTHER_USER, "남의 숨김 리뷰");
        othersHidden.hide(LocalDateTime.now());
        PlaceReview deleted = review(23L, REQUESTER, "삭제 리뷰");
        deleted.markDeleted(LocalDateTime.now());
        when(reviewRepository.findAllById(anyIterable())).thenReturn(List.of(visible, ownHidden, othersHidden, deleted));

        Map<TranslationTarget, TranslationSource> sources = resolver.resolve(REQUESTER, List.of(
                reviewContent(20L), reviewContent(21L), reviewContent(22L), reviewContent(23L), reviewContent(24L)));

        assertThat(sources).containsOnlyKeys(reviewContent(20L), reviewContent(21L));
        assertThat(sources.get(reviewContent(20L)).text()).isEqualTo("분위기 좋은 카페");
    }

    @Test
    void doesNotResolveCommentIdAsPlaceReview() {
        when(reviewRepository.findAllById(anyIterable())).thenReturn(List.of());

        Map<TranslationTarget, TranslationSource> sources = resolver.resolve(REQUESTER, List.of(reviewContent(10L)));

        assertThat(sources).isEmpty();
    }

    @Test
    void mapsEachDisplayedAddressFieldToItsOwnSource() {
        MapPlace place = mock(MapPlace.class);
        when(place.getId()).thenReturn(17L);
        when(place.isVisibleInDiscovery()).thenReturn(true);
        when(place.getOperatingStatus()).thenReturn(PlaceOperatingStatus.OPERATING);
        when(place.getAddress()).thenReturn("대표 주소 1");
        when(place.getRoadAddress()).thenReturn("연무장길 12-3");
        when(place.getJibunAddress()).thenReturn("성수동2가 273-13");
        when(placeRepository.findAllById(anyIterable())).thenReturn(List.of(place));

        Map<TranslationTarget, TranslationSource> sources = resolver.resolve(REQUESTER, List.of(
                placeField(TranslationField.ADDRESS), placeField(TranslationField.ROAD_ADDRESS),
                placeField(TranslationField.JIBUN_ADDRESS)));

        assertThat(sources.get(placeField(TranslationField.ADDRESS)).text()).isEqualTo("대표 주소 1");
        assertThat(sources.get(placeField(TranslationField.ROAD_ADDRESS)).text()).isEqualTo("연무장길 12-3");
        assertThat(sources.get(placeField(TranslationField.JIBUN_ADDRESS)).text()).isEqualTo("성수동2가 273-13");
    }

    private static TranslationTarget reviewContent(long id) {
        return new TranslationTarget(TranslationContentType.PLACE_REVIEW, id, TranslationField.CONTENT);
    }

    private static TranslationTarget placeField(TranslationField field) {
        return new TranslationTarget(TranslationContentType.PLACE, 17L, field);
    }

    private static PlaceReview review(long id, long userId, String content) {
        PlaceReview review = PlaceReview.create(mock(MapPlace.class), userId, "VIEW", List.of(), content, List.of(),
                LocalDateTime.now());
        ReflectionTestUtils.setField(review, "id", id);
        return review;
    }

    private static TranslationTarget postContent(long id) {
        return new TranslationTarget(TranslationContentType.POST, id, TranslationField.CONTENT);
    }

    private static TranslationTarget commentContent(long id) {
        return new TranslationTarget(TranslationContentType.COMMENT, id, TranslationField.CONTENT);
    }

    private static CommunityPost post(long id, long userId, String content) {
        CommunityPost post = CommunityPost.create("FREE", "제목", content, userId);
        ReflectionTestUtils.setField(post, "id", id);
        return post;
    }

    private static CommunityPostComment comment(long id, CommunityPost post, String content, Long parentId) {
        CommunityPostComment comment = CommunityPostComment.create(post, OTHER_USER, content);
        ReflectionTestUtils.setField(comment, "id", id);
        comment.replyTo(parentId);
        return comment;
    }
}
