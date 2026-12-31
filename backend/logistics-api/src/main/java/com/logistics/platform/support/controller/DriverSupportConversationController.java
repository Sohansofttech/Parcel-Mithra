package com.logistics.platform.support.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.support.dto.PortalSupportDtos.*;
import com.logistics.platform.support.service.PortalSupportService;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX+"/driver/support/tickets")
@PreAuthorize("hasRole('DRIVER')")
public class DriverSupportConversationController {
    private final PortalSupportService service; private final CurrentUserService currentUserService;
    public DriverSupportConversationController(PortalSupportService service,CurrentUserService currentUserService){this.service=service;this.currentUserService=currentUserService;}
    @GetMapping("/{ticketId}") public ResponseEntity<ApiResponse<Ticket>> detail(@PathVariable UUID ticketId){return ok(service.detail(currentUserService.requireUserId(),"DRIVER",ticketId),"Support conversation retrieved");}
    @PostMapping("/{ticketId}/messages") public ResponseEntity<ApiResponse<Ticket>> reply(@PathVariable UUID ticketId,@Valid @RequestBody ReplyRequest request){return ok(service.reply(currentUserService.requireUserId(),"DRIVER",ticketId,request.messageBody()),"Support reply submitted");}
    private <T> ResponseEntity<ApiResponse<T>> ok(T data,String message){return ResponseEntity.ok(ApiResponse.ok(data,message,MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));}
}
