package com.logistics.platform.support.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.support.dto.PortalSupportDtos.*;
import com.logistics.platform.support.service.PortalSupportService;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX+"/customers/support/tickets")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
public class CustomerSupportController {
    private final PortalSupportService service; private final CurrentUserService currentUserService;
    public CustomerSupportController(PortalSupportService service,CurrentUserService currentUserService){this.service=service;this.currentUserService=currentUserService;}
    @GetMapping public ResponseEntity<ApiResponse<List<Ticket>>> list(){return ok(service.list(currentUserService.requireUserId(),"CUSTOMER"),"Customer support tickets retrieved");}
    @PostMapping public ResponseEntity<ApiResponse<Ticket>> create(@Valid @RequestBody CreateTicketRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.create(currentUserService.requireUserId(),"CUSTOMER",request),"Support ticket created",cid()));}
    @GetMapping("/{ticketId}") public ResponseEntity<ApiResponse<Ticket>> detail(@PathVariable UUID ticketId){return ok(service.detail(currentUserService.requireUserId(),"CUSTOMER",ticketId),"Support conversation retrieved");}
    @PostMapping("/{ticketId}/messages") public ResponseEntity<ApiResponse<Ticket>> reply(@PathVariable UUID ticketId,@Valid @RequestBody ReplyRequest request){return ok(service.reply(currentUserService.requireUserId(),"CUSTOMER",ticketId,request.messageBody()),"Support reply submitted");}
    private <T> ResponseEntity<ApiResponse<T>> ok(T data,String message){return ResponseEntity.ok(ApiResponse.ok(data,message,cid()));}
    private static String cid(){return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);}
}
