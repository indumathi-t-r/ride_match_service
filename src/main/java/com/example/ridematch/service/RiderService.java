package com.example.ridematch.service;

import com.example.ridematch.entity.Rider;
import com.example.ridematch.exception.RiderNotFoundException;
import com.example.ridematch.repository.RiderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RiderService {

    private final RiderRepository riderRepository;

    public Rider getRider(Long id) {
        return riderRepository.findById(id)
            .orElseThrow(() -> new RiderNotFoundException(id));
    }

    public List<Rider> getAllRiders() {
        return riderRepository.findAll();
    }

    @Transactional
    public Rider createRider(Rider rider) {
        return riderRepository.save(rider);
    }
}
