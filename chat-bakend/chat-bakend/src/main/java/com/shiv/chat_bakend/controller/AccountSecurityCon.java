package com.shiv.chat_bakend.controller;

import com.shiv.chat_bakend.dto.auth.*;
import com.shiv.chat_bakend.service.AccountSecurityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

/**
 * Authenticated account security endpoints.
 * All operations derive the target account strictly from the authenticated {@link Principal}.
 */
@RestController
@RequestMapping("/account/security")
public class AccountSecurityCon {

    private final AccountSecurityService accountSecurityService;

    public AccountSecurityCon(AccountSecurityService accountSecurityService) {
        this.accountSecurityService = accountSecurityService;
    }

    @GetMapping("/status")
    public ResponseEntity<AccountSecurityStatusResDto> getStatus(Principal principal) {
        return ResponseEntity.ok(accountSecurityService.getSecurityStatus(principal.getName()));
    }

    @PostMapping("/totp/enroll")
    public ResponseEntity<TotpEnrollmentSetupResDto> startTotpEnrollment(Principal principal) {
        return ResponseEntity.ok(accountSecurityService.startExistingUserEnrollment(principal.getName()));
    }

    @PostMapping("/totp/confirm")
    public ResponseEntity<RecoveryCodesResDto> confirmTotpEnrollment(
            @Valid @RequestBody TotpCodeReqDto reqDto,
            Principal principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                accountSecurityService.confirmExistingUserEnrollment(
                        principal.getName(),
                        reqDto,
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/password/change")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody PasswordChangeReqDto reqDto,
            Principal principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                accountSecurityService.changePassword(
                        principal.getName(),
                        reqDto,
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/recovery-codes/regenerate")
    public ResponseEntity<RecoveryCodesResDto> regenerateRecoveryCodes(
            @Valid @RequestBody TotpCodeReqDto reqDto,
            Principal principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                accountSecurityService.regenerateRecoveryCodes(
                        principal.getName(),
                        reqDto,
                        servletRequest.getRemoteAddr()
                )
        );
    }
}
