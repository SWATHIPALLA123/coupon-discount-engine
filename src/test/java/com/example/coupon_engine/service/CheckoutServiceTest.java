package com.example.coupon_engine.service;

import com.example.coupon_engine.dto.CheckoutRequest;
import com.example.coupon_engine.dto.OrderCheckoutResponse;
import com.example.coupon_engine.model.Coupon;
import com.example.coupon_engine.model.CouponType;
import com.example.coupon_engine.model.UserCoupon;
import com.example.coupon_engine.exception.*;
import com.example.coupon_engine.repository.CouponRepository;
import com.example.coupon_engine.repository.OrderDiscountRepository;
import com.example.coupon_engine.repository.OrderRepository;
import com.example.coupon_engine.repository.UserCouponRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class CheckoutServiceTest {

    @Autowired
    private CheckoutService checkoutService;

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private UserCouponRepository userCouponRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderDiscountRepository orderDiscountRepository;

    @BeforeEach
    @AfterEach
    public void cleanUp() {
        orderDiscountRepository.deleteAll();
        userCouponRepository.deleteAll();
        orderRepository.deleteAll();
        couponRepository.deleteAll();
    }

    @Test
    public void testFlatDiscountApplication() {
        Coupon coupon = new Coupon("FLAT10", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(10), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("FLAT10"), BigDecimal.valueOf(50.00), "Electronics");
        OrderCheckoutResponse response = checkoutService.checkout(request);

        assertEquals(BigDecimal.valueOf(50.00), response.getOriginalAmount());
        assertEquals(0, response.getTotalDiscount().compareTo(BigDecimal.valueOf(10.00)));
        assertEquals(0, response.getFinalAmount().compareTo(BigDecimal.valueOf(40.00)));
        assertEquals(1, response.getAppliedDiscounts().size());
        assertEquals("FLAT10", response.getAppliedDiscounts().get(0).getCouponCode());
    }

    @Test
    public void testPercentageDiscountApplication() {
        Coupon coupon = new Coupon("PCT20", CouponType.PERCENTAGE, BigDecimal.valueOf(20.00), null, null,
                LocalDateTime.now().plusDays(10), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("PCT20"), BigDecimal.valueOf(150.00), "Books");
        OrderCheckoutResponse response = checkoutService.checkout(request);

        assertEquals(BigDecimal.valueOf(150.00), response.getOriginalAmount());
        assertEquals(0, response.getTotalDiscount().compareTo(BigDecimal.valueOf(30.00))); // 20% of 150 = 30
        assertEquals(0, response.getFinalAmount().compareTo(BigDecimal.valueOf(120.00)));
    }

    @Test
    public void testConditionalDiscountApplication_Valid() {
        Coupon coupon = new Coupon("COND15", CouponType.CONDITIONAL, BigDecimal.valueOf(15.00), BigDecimal.valueOf(100.00), "Electronics",
                LocalDateTime.now().plusDays(10), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("COND15"), BigDecimal.valueOf(120.00), "Electronics");
        OrderCheckoutResponse response = checkoutService.checkout(request);

        assertEquals(0, response.getTotalDiscount().compareTo(BigDecimal.valueOf(15.00)));
        assertEquals(0, response.getFinalAmount().compareTo(BigDecimal.valueOf(105.00)));
    }

    @Test
    public void testConditionalDiscountApplication_InvalidCategory() {
        Coupon coupon = new Coupon("COND15", CouponType.CONDITIONAL, BigDecimal.valueOf(15.00), BigDecimal.valueOf(100.00), "Electronics",
                LocalDateTime.now().plusDays(10), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("COND15"), BigDecimal.valueOf(120.00), "Books");
        assertThrows(CategoryNotApplicableException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testConditionalDiscountApplication_InvalidMinOrderAmount() {
        Coupon coupon = new Coupon("COND15", CouponType.CONDITIONAL, BigDecimal.valueOf(15.00), BigDecimal.valueOf(100.00), "Electronics",
                LocalDateTime.now().plusDays(10), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("COND15"), BigDecimal.valueOf(80.00), "Electronics");
        assertThrows(MinimumOrderValueException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testExpiredCoupon() {
        Coupon coupon = new Coupon("EXPIRED", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().minusDays(1), 100, true);
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("EXPIRED"), BigDecimal.valueOf(50.00), "Electronics");
        assertThrows(CouponExpiredException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testUsageLimitExceeded() {
        Coupon coupon = new Coupon("LIMIT", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 5, true);
        coupon.setUsageCount(5); // Limit reached
        couponRepository.save(coupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("LIMIT"), BigDecimal.valueOf(50.00), "Electronics");
        assertThrows(CouponLimitExceededException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testUserCouponAlreadyUsed() {
        Coupon coupon = new Coupon("SINGLE_USE", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        couponRepository.save(coupon);

        UserCoupon userCoupon = new UserCoupon(1L, coupon, true); // Already used
        userCouponRepository.save(userCoupon);

        CheckoutRequest request = new CheckoutRequest(1L, Collections.singletonList("SINGLE_USE"), BigDecimal.valueOf(50.00), "Electronics");
        assertThrows(CouponAlreadyUsedException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testNonCombinableCouponCombination() {
        Coupon coupon1 = new Coupon("COMB1", CouponType.FLAT, BigDecimal.valueOf(5.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        Coupon coupon2 = new Coupon("NONCOMB", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 100, false); // Combinable = false
        couponRepository.save(coupon1);
        couponRepository.save(coupon2);

        CheckoutRequest request = new CheckoutRequest(1L, Arrays.asList("COMB1", "NONCOMB"), BigDecimal.valueOf(50.00), "Electronics");
        assertThrows(CouponCombinationException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testDuplicateCouponCodes() {
        Coupon coupon1 = new Coupon("DUP", CouponType.FLAT, BigDecimal.valueOf(5.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        couponRepository.save(coupon1);

        CheckoutRequest request = new CheckoutRequest(1L, Arrays.asList("DUP", "DUP"), BigDecimal.valueOf(50.00), "Electronics");
        assertThrows(CouponCombinationException.class, () -> checkoutService.checkout(request));
    }

    @Test
    public void testMultipleCombinableCouponsAppliedSequentially() {
        Coupon coupon1 = new Coupon("FLAT5", CouponType.FLAT, BigDecimal.valueOf(5.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        Coupon coupon2 = new Coupon("PCT10", CouponType.PERCENTAGE, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        couponRepository.save(coupon1);
        couponRepository.save(coupon2);

        // Apply FLAT5 then PCT10. Order total: 100.
        // Step 1: 100 - 5 (FLAT5) = 95.
        // Step 2: 95 - 9.5 (10% of 95) = 85.50. Total discount = 14.50.
        CheckoutRequest request = new CheckoutRequest(1L, Arrays.asList("FLAT5", "PCT10"), BigDecimal.valueOf(100.00), "Electronics");
        OrderCheckoutResponse response = checkoutService.checkout(request);

        assertEquals(0, response.getTotalDiscount().compareTo(BigDecimal.valueOf(14.50)));
        assertEquals(0, response.getFinalAmount().compareTo(BigDecimal.valueOf(85.50)));
    }

    @Test
    public void testConcurrentCouponApplicationForSameUser() throws InterruptedException {
        Coupon coupon = new Coupon("ONCE", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 100, true);
        couponRepository.save(coupon);

        // User 1 has a single-use assignment of the coupon
        UserCoupon userCoupon = new UserCoupon(1L, coupon, false);
        userCouponRepository.save(userCoupon);

        int threadCount = 10;
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch finishLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executorService.submit(() -> {
                try {
                    latch.await(); // wait for the start gun
                    checkoutService.checkout(new CheckoutRequest(1L, Collections.singletonList("ONCE"), BigDecimal.valueOf(50.00), "Electronics"));
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                } finally {
                    finishLatch.countDown();
                }
            });
        }

        latch.countDown(); // fire!
        finishLatch.await(5, TimeUnit.SECONDS);
        executorService.shutdown();

        // Exactly 1 request should succeed; the other 9 must fail because the coupon was marked used on the first transaction commit
        assertEquals(1, successCount.get());
        assertEquals(9, failureCount.get());

        // Verify database state: usage_count should be 1 and UserCoupon used_flag should be true
        Coupon updatedCoupon = couponRepository.findByCode("ONCE").orElseThrow();
        assertEquals(1, updatedCoupon.getUsageCount());

        UserCoupon updatedUserCoupon = userCouponRepository.findByUserIdAndCouponCode(1L, "ONCE").orElseThrow();
        assertTrue(updatedUserCoupon.getUsedFlag());
    }

    @Test
    public void testConcurrentGlobalUsageLimit() throws InterruptedException {
        // Global usage limit is exactly 3
        Coupon coupon = new Coupon("GLOBAL3", CouponType.FLAT, BigDecimal.valueOf(10.00), null, null,
                LocalDateTime.now().plusDays(1), 3, true);
        couponRepository.save(coupon);

        int threadCount = 10;
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch finishLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        // 10 different users attempting to apply the coupon concurrently
        for (int i = 0; i < threadCount; i++) {
            final long userId = i + 1;
            executorService.submit(() -> {
                try {
                    latch.await();
                    checkoutService.checkout(new CheckoutRequest(userId, Collections.singletonList("GLOBAL3"), BigDecimal.valueOf(50.00), "Electronics"));
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                } finally {
                    finishLatch.countDown();
                }
            });
        }

        latch.countDown();
        finishLatch.await(5, TimeUnit.SECONDS);
        executorService.shutdown();

        // Exactly 3 requests should succeed; the other 7 must fail
        assertEquals(3, successCount.get());
        assertEquals(7, failureCount.get());

        Coupon updatedCoupon = couponRepository.findByCode("GLOBAL3").orElseThrow();
        assertEquals(3, updatedCoupon.getUsageCount());
    }
}
