package com.resume_analyzer;

import com.resume_analyzer.entity.*;
import com.resume_analyzer.controller.ReviewController;
import com.resume_analyzer.service.ExcelExportService;
import com.resume_analyzer.dto.*;
import org.springframework.mock.web.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ReviewUiTest {
    @Test void pagesRender() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var servlet = new MockServletContext();
        var app = JakartaServletWebApplication.buildApplication(servlet);
        var request = new MockHttpServletRequest(servlet);
        var ctx = new WebContext(app.buildExchange(request,new MockHttpServletResponse()));
        for (String page:List.of("index","login","signup"))
            assertTrue(engine.process(page,ctx).contains("Log in"));
        var user = new User();
        user.setPlan(SubscriptionPlan.STARTER);
        user.setUsage(new Usage());
        request.getSession().setAttribute("user",user);
        ctx = new WebContext(app.buildExchange(request,new MockHttpServletResponse()));
        assertTrue(engine.process("upload",ctx).contains("Log out"));
        assertTrue(engine.process("usage",ctx).contains("100"));
        assertTrue(engine.process("index",ctx).contains("Workspace"));
    }

    @Test void exportReviewedScores() throws Exception {
        var candidate = new CandidateScore();
        candidate.setName("Sample");
        candidate.setOverallScore(82);
        candidate.setConfidence(.87);
        var controller = new ReviewController(null,null,new ExcelExportService());
        byte[] bytes = controller.export(new ProcessResultResponse(List.of(candidate)));
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            assertEquals(82,workbook.getSheetAt(0).getRow(1).getCell(4).getNumericCellValue());
        }
    }
}
