package com.logistics.platform.support.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import com.logistics.platform.support.dto.PortalSupportDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class PortalSupportService {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private final JdbcTemplate jdbc;
    public PortalSupportService(ObjectProvider<JdbcTemplate> jdbcProvider){this.jdbc=jdbcProvider.getIfAvailable();}

    @Transactional(readOnly=true)
    public List<Ticket> list(UUID userId,String role){
        requireConfigured();
        return jdbc.query("SELECT t.id,t.ticket_number,t.category,t.subject,t.description,t.priority::TEXT,t.status::TEXT,t.created_at,b.booking_number " +
                "FROM public.support_tickets t LEFT JOIN public.bookings b ON b.id=t.booking_id WHERE t.requester_id=? ORDER BY t.created_at DESC",
                (rs,i)->new Ticket(rs.getObject("id",UUID.class),rs.getString("ticket_number"),role,null,rs.getString("booking_number"),rs.getString("category"),rs.getString("subject"),rs.getString("description"),rs.getString("priority"),apiStatus(rs.getString("status")),instant(rs.getTimestamp("created_at")),List.of()),userId);
    }

    @Transactional
    public Ticket create(UUID userId,String role,CreateTicketRequest request){
        requireConfigured();
        String normalizedRole=requirePortalRole(role);
        String category=request.category().trim().toUpperCase(Locale.ROOT);
        String bookingNumber=request.bookingNumber()==null?null:request.bookingNumber().trim();
        UUID bookingId=null;
        if(bookingNumber!=null&&!bookingNumber.isBlank()){
            String sql="CUSTOMER".equals(normalizedRole)
                    ? "SELECT b.id FROM public.bookings b JOIN public.customer_profiles cp ON cp.id=b.customer_id WHERE b.booking_number=? AND cp.user_id=?"
                    : "SELECT b.id FROM public.bookings b JOIN public.driver_profiles dp ON dp.id=b.driver_id WHERE b.booking_number=? AND dp.user_id=?";
            List<UUID> booking=jdbc.query(sql,(rs,i)->rs.getObject(1,UUID.class),bookingNumber,userId);
            if(booking.isEmpty())throw new ApiException(HttpStatus.FORBIDDEN,"SUPPORT_BOOKING_OWNERSHIP","Booking is not owned by the authenticated account.");
            bookingId=booking.getFirst();
        }
        String ticketNumber="PM-TKT-"+DATE.format(Instant.now())+"-"+UUID.randomUUID().toString().replace("-","").substring(0,8).toUpperCase(Locale.ROOT);
        UUID id=jdbc.queryForObject("INSERT INTO public.support_tickets(ticket_number,requester_id,booking_id,category,subject,description,priority,status) VALUES(?,?,?,?,?,?,'MEDIUM','OPEN') RETURNING id",
                UUID.class,ticketNumber,userId,bookingId,category,request.subject().trim(),request.description().trim());
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "support:created:" + id,
                        "SUPPORT_TICKET_CREATED",
                        com.logistics.platform.events.AdminEventCategory.SUPPORT,
                        userId,
                        normalizedRole,
                        bookingId,
                        "SUPPORT_TICKET",
                        id,
                        "New " + normalizedRole + " Support Ticket — " + ticketNumber,
                        request.subject().trim() + (bookingNumber != null && !bookingNumber.isBlank() ? " (Booking: " + bookingNumber + ")" : ""),
                        "/super-admin/support",
                        java.util.Map.of("ticketNumber", ticketNumber, "category", category, "requesterRole", normalizedRole)
                )
        );
        return detail(userId,normalizedRole,id);
    }

    @Transactional(readOnly=true)
    public Ticket detail(UUID userId,String role,UUID ticketId){
        requireConfigured();
        String normalizedRole=requirePortalRole(role);
        List<Ticket> rows=jdbc.query("SELECT t.id,t.ticket_number,t.category,t.subject,t.description,t.priority::TEXT,t.status::TEXT,t.created_at,b.booking_number,p.full_name " +
                "FROM public.support_tickets t JOIN public.profiles p ON p.id=t.requester_id LEFT JOIN public.bookings b ON b.id=t.booking_id " +
                "WHERE t.id=? AND t.requester_id=?",(rs,i)->new Ticket(rs.getObject("id",UUID.class),rs.getString("ticket_number"),normalizedRole,rs.getString("full_name"),rs.getString("booking_number"),rs.getString("category"),rs.getString("subject"),rs.getString("description"),rs.getString("priority"),apiStatus(rs.getString("status")),instant(rs.getTimestamp("created_at")),List.of()),ticketId,userId);
        if(rows.isEmpty())throw new ResourceNotFoundException("Support ticket not found.");
        Ticket ticket=rows.getFirst();
        List<TicketMessage> messages=jdbc.query("SELECT m.id,m.sender_id,p.full_name,m.message_body,m.created_at FROM public.support_messages m JOIN public.profiles p ON p.id=m.sender_id WHERE m.ticket_id=? AND m.is_internal=FALSE ORDER BY m.created_at",
                (rs,i)->new TicketMessage(rs.getObject("id",UUID.class),rs.getObject("sender_id",UUID.class),rs.getString("full_name"),rs.getString("message_body"),instant(rs.getTimestamp("created_at"))),ticketId);
        return new Ticket(ticket.id(),ticket.ticketNumber(),ticket.requesterRole(),ticket.requesterName(),ticket.bookingNumber(),ticket.category(),ticket.subject(),ticket.description(),ticket.priority(),ticket.status(),ticket.createdAt(),messages);
    }

    @Transactional
    public Ticket reply(UUID userId,String role,UUID ticketId,String body){
        requireConfigured();
        String normalizedRole=requirePortalRole(role);
        List<String> statuses=jdbc.query("SELECT status::TEXT FROM public.support_tickets WHERE id=? AND requester_id=? FOR UPDATE",(rs,i)->rs.getString(1),ticketId,userId);
        if(statuses.isEmpty())throw new ResourceNotFoundException("Support ticket not found.");
        if(List.of("RESOLVED","CLOSED").contains(statuses.getFirst()))throw new ApiException(HttpStatus.CONFLICT,"SUPPORT_TICKET_CLOSED","This ticket is closed. Ask Support to reopen it before replying.");
        jdbc.update("INSERT INTO public.support_messages(ticket_id,sender_id,message_body,is_internal) VALUES(?,?,?,FALSE)",ticketId,userId,body.trim());
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "support:reply:" + ticketId + ":" + UUID.randomUUID(),
                        "SUPPORT_TICKET_REPLIED",
                        com.logistics.platform.events.AdminEventCategory.SUPPORT,
                        userId,
                        normalizedRole,
                        null,
                        "SUPPORT_TICKET",
                        ticketId,
                        normalizedRole + " Replied to Support Ticket",
                        "New message added on ticket " + ticketId + ".",
                        "/super-admin/support",
                        java.util.Map.of("requesterRole", normalizedRole)
                )
        );
        return detail(userId,normalizedRole,ticketId);
    }

    private static String requirePortalRole(String role){
        if("CUSTOMER".equals(role)||"DRIVER".equals(role))return role;
        throw new ApiException(HttpStatus.FORBIDDEN,"SUPPORT_PORTAL_FORBIDDEN","Support is available to customer and driver accounts only.");
    }
    private void requireConfigured(){if(jdbc==null)throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"SUPPORT_UNAVAILABLE","Support ticket storage is not configured.");}
    private static String apiStatus(String status){return "WAITING_USER".equals(status)?"WAITING_FOR_USER":status;}
    private static Instant instant(Timestamp value){return value==null?null:value.toInstant();}
}
