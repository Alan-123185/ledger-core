package com.xushu.payengine.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.dto.ReconRunRequest;
import com.xushu.payengine.dto.SettleBatchRequest;
import com.xushu.payengine.dto.SettleBatchResponse;
import com.xushu.payengine.mapper.SettleBatchMapper;
import com.xushu.payengine.schema.SettleBatch;
import com.xushu.payengine.service.ReconService;
import com.xushu.payengine.service.SettleService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTasks.class);
    private static final int BATCH_STATUS_PENDING = 1;

    private final SettleService settleService;
    private final ReconService reconService;
    private final SettleBatchMapper settleBatchMapper;

    /**
     * 每天凌晨 1 点对昨天执行 T+1 结算，并补执行之前未完成的待结算批次
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void settle() {
        LocalDate settleDate = LocalDate.now().minusDays(1);
        try {
            SettleBatchRequest request = new SettleBatchRequest();
            request.setSettleDate(settleDate);
            SettleBatchResponse batch = settleService.createBatch(request);
            settleService.execute(batch.getBatchNo());
        } catch (Exception e) {
            log.error("T+1 结算失败, settleDate={}", settleDate, e);
        }
        retryPendingBatches();
    }

    private void retryPendingBatches() {
        List<SettleBatch> pendingBatches = settleBatchMapper.selectList(
                new LambdaQueryWrapper<SettleBatch>()
                        .eq(SettleBatch::getStatus, BATCH_STATUS_PENDING));
        for (SettleBatch batch : pendingBatches) {
            try {
                settleService.execute(batch.getBatchNo());
            } catch (Exception e) {
                log.error("补执行结算批次失败, batchNo={}", batch.getBatchNo(), e);
            }
        }
    }

    /**
     * 每天凌晨 2 点对昨天执行对账
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void recon() {
        LocalDate reconDate = LocalDate.now().minusDays(1);
        try {
            ReconRunRequest request = new ReconRunRequest();
            request.setReconDate(reconDate);
            reconService.run(request);
        } catch (Exception e) {
            log.error("对账失败, reconDate={}", reconDate, e);
        }
    }
}
