package com.shiv.chat_bakend.controller;

import com.shiv.chat_bakend.dto.auth.*;
import com.shiv.chat_bakend.service.AccountSecurityService;
import com.shiv.chat_bakend.service.AuthSer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

//Description :- This is the controller that will handle all login, register, TOTP confirm, and password reset flows
@RestController
@RequestMapping("/auth")
@Slf4j
public class AuthCon {
    @Autowired
    private AuthSer authSer;

    @Autowired
    private AccountSecurityService accountSecurityService;

    @PostMapping("/register")
    public ResponseEntity<RegisterInitResDto> registerUser(
            @Valid @RequestBody RegisterReqDto reqDto,
            HttpServletRequest servletRequest
    ) {
        log.info("Processing registration initialization request");
        return authSer.register(reqDto, servletRequest.getRemoteAddr());
    }

    @PostMapping("/totp/confirm")
    public ResponseEntity<RecoveryCodesResDto> confirmRegistrationTotp(
            @Valid @RequestBody TotpConfirmReqDto reqDto,
            HttpServletRequest servletRequest
    ) {
        log.info("Processing registration TOTP confirmation request");
        return ResponseEntity.ok(
                accountSecurityService.confirmRegistrationEnrollment(reqDto, servletRequest.getRemoteAddr())
        );
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LogReqDto reqDto, HttpServletRequest servletRequest) {
        log.info("Processing login request");
        if (reqDto == null) return ResponseEntity.badRequest().body("Provide valid login details");
        return authSer.login(reqDto, servletRequest);
    }

    @PostMapping("/password-reset/initiate")
    public ResponseEntity<Map<String, String>> initiatePasswordReset(
            @Valid @RequestBody PasswordResetInitReqDto reqDto,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                accountSecurityService.initiatePasswordReset(reqDto, servletRequest.getRemoteAddr())
        );
    }

    @PostMapping("/password-reset/complete")
    public ResponseEntity<Map<String, String>> completePasswordReset(
            @Valid @RequestBody PasswordResetCompleteReqDto reqDto,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                accountSecurityService.completePasswordReset(reqDto, servletRequest.getRemoteAddr())
        );
    }

    @GetMapping("/health")
    public String checkHealth() {
        return "Server is running";
    }

    @GetMapping("/session")
    public String getSession(HttpServletRequest servletRequest) {
        HttpSession session = servletRequest.getSession();
        Integer count = (Integer) session.getAttribute("count");
        if (count == null) count = 1;
        else count++;
        session.setAttribute("count", count);
        return "SessionId : " + session.getId() + " Count : " + count;
    }
}
