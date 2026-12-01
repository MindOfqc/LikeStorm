package com.qc.likestorm;

import cn.hutool.core.util.RandomUtil;
import com.qc.likestorm.model.entity.User;
import com.qc.likestorm.service.BlogService;
import com.qc.likestorm.service.ThumbService;
import com.qc.likestorm.service.UserService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ThumbBackendApplicationTests {

    @Resource
    private ThumbService thumbService;

    @Resource
    private UserService userService;

    @Resource
    private BlogService blogService;

    @Test
    void contextLoads() {
        System.out.println(thumbService.list());
        System.out.println(userService.list());
        System.out.println(blogService.list());
    }

    @Test
    void addUser() {
        for (int i = 0; i < 50000; i++) {
            User user = new User();
            user.setUsername(RandomUtil.randomString(6));
            userService.save(user);
        }
    }

    @Resource
    private MockMvc mockMvc;

    @Test
    void userIdCannotBeUsedAsLogin() throws Exception {
        mockMvc.perform(get("/user/login").param("userId", "1"))
                .andExpect(status().isMethodNotAllowed());
    }


}
