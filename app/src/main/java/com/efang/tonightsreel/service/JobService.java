package com.efang.tonightsreel.service;

import com.efang.tonightsreel.dto.JobsResponse;
import com.efang.tonightsreel.exception.MemberNotFoundException;
import com.efang.tonightsreel.repository.FetchQueueRepository;
import com.efang.tonightsreel.repository.MemberRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class JobService {

    private final MemberRepository members;
    private final FetchQueueRepository queue;

    public JobService(MemberRepository members, FetchQueueRepository queue) {
        this.members = members;
        this.queue = queue;
    }

    // If unknown member
    public JobsResponse progress(UUID member) {
        if (!members.exists(member)) throw new MemberNotFoundException(member);
        return queue.progress(member);
    }
}
