package com.efang.tonightsreel.service;

import com.efang.tonightsreel.repository.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;

// 30 days after the last visit a member and their films are deleted
@Service
public class RetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    private final MemberRepository members;
    private final SampleService sample;
    private final Duration maxIdle;

    public RetentionJob(MemberRepository members, SampleService sample,
                        @Value("${retention.max-idle}") Duration maxIdle) {
        this.members = members;
        this.sample = sample;
        this.maxIdle = maxIdle;
    }

    @Scheduled(cron = "${retention.purge-cron}")
    public int purge() {
        int deleted = members.purgeIdle(maxIdle, sample.id());
        if (deleted > 0) log.info("Purged {} members idle for over {}", deleted, maxIdle);
        return deleted;
    }
}
