package com.example.salon_management.service.impl;

import com.example.salon_management.dto.PaymentForm;
import com.example.salon_management.entity.*;
import com.example.salon_management.repository.*;
import com.example.salon_management.service.PaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final CustomerRepository customerRepository;
    private final PromotionRepository promotionRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final ProductUsageRepository productUsageRepository;

    public PaymentServiceImpl(PaymentRepository paymentRepository,
                              CustomerRepository customerRepository,
                              PromotionRepository promotionRepository,
                              ServiceItemRepository serviceItemRepository,
                              ProductUsageRepository productUsageRepository) {
        this.paymentRepository = paymentRepository;
        this.customerRepository = customerRepository;
        this.promotionRepository = promotionRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.productUsageRepository = productUsageRepository;
    }

    // ================== Truy vấn ==================

    @Override
    public List<Payment> findAllDesc() {
        return paymentRepository.findAllByOrderByPaidAtDesc();
    }

    @Override
    public List<Payment> findByPaidAtBetweenDesc(LocalDateTime start, LocalDateTime end) {
        return paymentRepository.findByPaidAtBetweenOrderByPaidAtDesc(start, end);
    }

    // ================== Tạo mới Payment ==================

    @Override
    @Transactional
    public Payment create(PaymentForm form) {
        Customer customer = (form.getCustomerId() == null) ? null :
                customerRepository.findById(form.getCustomerId()).orElse(null);

        List<ServiceItem> services = (form.getServiceIds() == null || form.getServiceIds().isEmpty()) ?
                Collections.emptyList() :
                serviceItemRepository.findAllById(form.getServiceIds());

        List<ProductUsage> products = (form.getProductIds() == null || form.getProductIds().isEmpty()) ?
                Collections.emptyList() :
                productUsageRepository.findAllById(form.getProductIds());

        BigDecimal totalBefore = BigDecimal.ZERO;
        List<PaymentItem> items = new ArrayList<>();

        for (ServiceItem s : services) {
            BigDecimal price = nvl(s.getPrice());
            totalBefore = totalBefore.add(price);

            PaymentItem item = new PaymentItem();
            item.setType(PaymentItem.ItemType.SERVICE);
            item.setRefId(s.getId());
            item.setName(s.getName());
            item.setQuantity(1);
            item.setUnitPrice(price);
            item.setLineAmount(price);
            items.add(item);
        }

        for (ProductUsage pu : products) {
            BigDecimal price = nvl(pu.getPrice());
            BigDecimal qty = quantityToBigDecimal(pu.getQuantityUsed());
            BigDecimal lineAmount = price.multiply(qty);
            totalBefore = totalBefore.add(lineAmount);

            PaymentItem item = new PaymentItem();
            item.setType(PaymentItem.ItemType.PRODUCT);
            item.setRefId(pu.getId());
            // Giả định 'getProduct()' tồn tại trên 'ProductUsage' và trả về 'Product' có 'getName()'
            // Nếu không, bạn có thể thay thế bằng tên chung như "Sản phẩm"
            item.setName(puD.getProduct() != null ? pu.getProduct().getName() : "Sản phẩm");

            // FIX: Lỗi 'Long cannot be converted to Integer'
            // Thêm .intValue() để chuyển đổi từ Long (getQuantityUsed) sang Integer (setQuantity)
            item.setQuantity(pu.getQuantityUsed() != null ? pu.getQuantityUsed().intValue() : 1);

            item.setUnitPrice(price);
            item.setLineAmount(lineAmount);
            items.add(item);
        }

        Promotion promo = (form.getPromotionId() == null) ? null :
                promotionRepository.findById(form.getPromotionId()).orElse(null);

        BigDecimal discountPercentBD = BigDecimal.ZERO;
        if (promo != null && promo.getPercent() != null) {
            if (promo.getPercent() instanceof Number) {
                discountPercentBD = new BigDecimal(((Number) promo.getPercent()).toString());
            } else {
                discountPercentBD = new BigDecimal(promo.getPercent().toString());
            }
        }

        BigDecimal discountAmount = totalBefore
                .multiply(discountPercentBD)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        BigDecimal totalAfter = totalBefore.subtract(discountAmount);
        if (totalAfter.compareTo(BigDecimal.ZERO) < 0) totalAfter = BigDecimal.ZERO;

        Payment payment = new Payment();
        payment.setCustomer(customer);
        payment.setPromotion(promo);
        payment.setMethod(form.getMethod());
        payment.setPaidAt(form.getPaidAt() != null ? form.getPaidAt() : LocalDateTime.now());
        payment.setBookingCode(form.getBookingCode());
        payment.setTotalBefore(totalBefore);
        payment.setDiscountPercent(discountPercentBD.intValue());
        payment.setDiscountAmount(discountAmount);
        payment.setTotalAfter(totalAfter);

        for (PaymentItem item : items) {
            payment.addItem(item);
        }

        return paymentRepository.save(payment);
    }

    // ================== Helper ==================

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private BigDecimal quantityToBigDecimal(Object qtyObj) {
        if (qtyObj == null) return BigDecimal.ONE;
        if (qtyObj instanceof BigDecimal) return (BigDecimal) qtyObj;
        if (qtyObj instanceof Integer) return BigDecimal.valueOf((Integer) qtyObj);
        if (qtyObj instanceof Long) return BigDecimal.valueOf((Long) qtyObj);
        return new BigDecimal(qtyObj.toString());
    }
}