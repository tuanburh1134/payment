package com.example.salon_management.controller;

import com.example.salon_management.dto.PaymentForm;
import com.example.salon_management.entity.Booking;
import com.example.salon_management.entity.Payment;
import com.example.salon_management.entity.PaymentMethod;
import com.example.salon_management.repository.BookingRepository;
import com.example.salon_management.repository.PromotionRepository;
import com.example.salon_management.service.PaymentService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final BookingRepository bookingRepository;
    private final PromotionRepository promotionRepository;

    public PaymentController(PaymentService paymentService,
                             BookingRepository bookingRepository,
                             PromotionRepository promotionRepository) {
        this.paymentService = paymentService;
        this.bookingRepository = bookingRepository;
        this.promotionRepository = promotionRepository;
    }

    @GetMapping
    public String list(
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "q", required = false) String q,
            Model model) {

        List<Payment> payments;
        if (from != null && to != null) {
            var start = from.atStartOfDay();
            var end = to.atTime(23, 59, 59);
            payments = paymentService.findByPaidAtBetweenDesc(start, end);
        } else {
            payments = paymentService.findAllDesc();
        }

        if (q != null && !q.isBlank()) {
            String lowerQ = q.toLowerCase().trim();
            payments = payments.stream()
                    .filter(p -> (p.getBookingCode() != null && p.getBookingCode().toLowerCase().contains(lowerQ))
                            || (p.getCustomer() != null && p.getCustomer().getName() != null && p.getCustomer().getName().toLowerCase().contains(lowerQ))
                    )
                    .collect(Collectors.toList());
        }


        model.addAttribute("payments", payments);
        model.addAttribute("pageTitle", "Quản lý thanh toán");
        return "payment/list";
    }

    @GetMapping("/new")
    public String showCreate(Model model) {
        PaymentForm form = new PaymentForm();
        form.setPaidAt(LocalDateTime.now());

        model.addAttribute("form", form);
        model.addAttribute("pageTitle", "Tạo thanh toán");
        model.addAttribute("bookings", bookingRepository.findAll());
        model.addAttribute("promotions", promotionRepository.findAll());
        model.addAttribute("methods", PaymentMethod.values());
        return "payment/form";
    }

    @PostMapping
    public String save(@ModelAttribute("form") PaymentForm form,
                       RedirectAttributes ra) {

        if (form.getBookingId() == null) {
            ra.addFlashAttribute("error", "Vui lòng chọn một đặt lịch");
            return "redirect:/payments/new";
        }

        Booking booking = bookingRepository.findById(form.getBookingId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đặt lịch"));

        // Giả định 'Booking' có 'getBookingCode()'
        String bookingCode = (booking.getBookingCode() != null) ? booking.getBookingCode() : "BK-" + booking.getId();
        form.setBookingCode(bookingCode);

        // --- Điền thông tin từ Booking vào Form ---
        if (booking.getCustomer() != null) form.setCustomerId(booking.getCustomer().getId());

        // FIX: Hoàn nguyên về code gốc.
        // Giả định 'Booking' có 'getService()' trả về 1 object (ví dụ ServiceItem) có 'getId()'.
        if (booking.getService() != null) {
            form.setServiceIds(Collections.singletonList(booking.getService().getId()));
        } else {
            form.setServiceIds(Collections.emptyList());
        }

        if (form.getProductIds() == null) {
            form.setProductIds(Collections.emptyList());
        }

        if (form.getPaidAt() == null) form.setPaidAt(LocalDateTime.now());

        Payment p = paymentService.create(form);
        ra.addFlashAttribute("success", "Đã tạo thanh toán " + p.getBookingCode() + " (ID: #" + p.getId() + ")");
        return "redirect:/payments";
    }
}