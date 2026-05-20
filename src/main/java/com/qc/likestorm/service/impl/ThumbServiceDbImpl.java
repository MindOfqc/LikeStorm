package com.qc.likestorm.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qc.likestorm.mapper.ThumbMapper;
import com.qc.likestorm.model.dto.thumb.DoThumbRequest;
import com.qc.likestorm.model.entity.Blog;
import com.qc.likestorm.model.entity.Thumb;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.BlogService;
import com.qc.likestorm.service.ThumbService;
import com.qc.likestorm.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Database-backed baseline used before the Redis and Pulsar stages. */
@Service("thumbService")
@RequiredArgsConstructor
public class ThumbServiceDbImpl extends ServiceImpl<ThumbMapper, Thumb> implements ThumbService {

    private final UserService userService;
    private final BlogService blogService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public Boolean doThumb(DoThumbRequest requestData, HttpServletRequest request) {
        if (requestData == null || requestData.getBlogId() == null) {
            throw new IllegalArgumentException("blogId is required");
        }
        User user = requireUser(request);
        Long blogId = requestData.getBlogId();

        return transactionTemplate.execute(status -> {
            if (hasThumb(blogId, user.getId())) {
                throw new IllegalStateException("user has already liked this blog");
            }
            boolean updated = blogService.lambdaUpdate()
                    .eq(Blog::getId, blogId)
                    .setSql("thumbCount = thumbCount + 1")
                    .update();
            if (!updated) {
                throw new IllegalArgumentException("blog does not exist");
            }
            Thumb thumb = new Thumb();
            thumb.setUserId(user.getId());
            thumb.setBlogId(blogId);
            if (!save(thumb)) {
                throw new IllegalStateException("could not save like");
            }
            return true;
        });
    }

    @Override
    public Boolean undoThumb(DoThumbRequest requestData, HttpServletRequest request) {
        if (requestData == null || requestData.getBlogId() == null) {
            throw new IllegalArgumentException("blogId is required");
        }
        User user = requireUser(request);
        Long blogId = requestData.getBlogId();

        return transactionTemplate.execute(status -> {
            Thumb thumb = lambdaQuery()
                    .eq(Thumb::getUserId, user.getId())
                    .eq(Thumb::getBlogId, blogId)
                    .one();
            if (thumb == null) {
                throw new IllegalStateException("user has not liked this blog");
            }
            boolean updated = blogService.lambdaUpdate()
                    .eq(Blog::getId, blogId)
                    .gt(Blog::getThumbCount, 0)
                    .setSql("thumbCount = thumbCount - 1")
                    .update();
            if (!updated || !removeById(thumb.getId())) {
                throw new IllegalStateException("could not remove like");
            }
            return true;
        });
    }

    @Override
    public Boolean hasThumb(Long blogId, Long userId) {
        return lambdaQuery()
                .eq(Thumb::getBlogId, blogId)
                .eq(Thumb::getUserId, userId)
                .count() > 0;
    }

    private User requireUser(HttpServletRequest request) {
        User user = userService.getLoginUser(request);
        if (user == null || user.getId() == null) {
            throw new IllegalStateException("login is required");
        }
        return user;
    }
}
