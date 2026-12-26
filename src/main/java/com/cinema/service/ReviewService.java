package com.cinema.service;

import com.cinema.dao.ReviewDAO;
import com.cinema.model.Review;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;
import com.cinema.util.ConflictException;
import com.cinema.util.ValidationException;

import java.util.List;

public class ReviewService {
    private final ReviewDAO reviewDAO = new ReviewDAO();

    public List<Review> getVisibleReviewsForMovie(int movieId) {
        return reviewDAO.findByMovieId(movieId, true);
    }

    public List<Review> listAllReviews(User actor, Integer movieId, Boolean visibleFilter) {
        AuthorizationService.requireAdmin(actor);
        return reviewDAO.findAll(movieId, visibleFilter);
    }

    public boolean canReview(User actor, int movieId) {
        if (actor == null || movieId <= 0) return false;
        return reviewDAO.hasWatchedPaidMovie(actor.getId(), movieId)
                && reviewDAO.findByUserAndMovie(actor.getId(), movieId) == null;
    }

    public Review submitReview(User actor, int movieId, int rating, String comment) {
        AuthorizationService.requireLoggedIn(actor);
        if (rating < 1 || rating > 5) {
            throw new ValidationException("Số sao đánh giá phải từ 1 đến 5.");
        }
        if (!reviewDAO.hasWatchedPaidMovie(actor.getId(), movieId)) {
            throw new ValidationException("Bạn chỉ có thể đánh giá phim đã mua vé thanh toán và đã chiếu.");
        }
        if (reviewDAO.findByUserAndMovie(actor.getId(), movieId) != null) {
            throw new ConflictException("Bạn đã đánh giá phim này rồi.");
        }
        Review r = new Review();
        r.setUserId(actor.getId());
        r.setMovieId(movieId);
        r.setRating(rating);
        r.setComment(comment != null ? comment.trim() : "");
        r.setVisible(true);
        reviewDAO.insert(r);
        return r;
    }

    public void setReviewVisible(User actor, int reviewId, boolean visible) {
        AuthorizationService.requireAdmin(actor);
        reviewDAO.setVisible(reviewId, visible);
    }
}
