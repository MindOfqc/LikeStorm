package com.qc.likestorm.service;

import com.qc.likestorm.model.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.model.vo.BlogVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

public interface BlogService extends IService<Blog> {

    BlogVO getBlogVOById(long blogId, HttpServletRequest request);

    BlogVO getBlogVO(Blog blog, User loginUser);

    List<BlogVO> getBlogVOList(List<Blog> blogList, HttpServletRequest request);
}
