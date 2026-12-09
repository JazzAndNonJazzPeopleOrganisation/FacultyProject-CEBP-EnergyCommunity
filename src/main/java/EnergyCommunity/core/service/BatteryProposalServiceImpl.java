package EnergyCommunity.core.service;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import EnergyCommunity.core.model.BatteryProposalRequest;
import EnergyCommunity.core.model.House;
import EnergyCommunity.core.model.User;
import EnergyCommunity.core.repository.BatteryProposalRepository;
import EnergyCommunity.core.repository.HouseRepository;
import EnergyCommunity.core.repository.UserRepository;
import EnergyCommunity.messageBroker.event.ProposalAcceptedEvent;
import EnergyCommunity.messageBroker.producer.TelemetryEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class BatteryProposalServiceImpl implements BatteryProposalService {

    private static final Logger log = LoggerFactory.getLogger(BatteryProposalServiceImpl.class);

    private final BatteryProposalRepository proposalRepository;
    private final HouseRepository houseRepository;
    private final UserRepository userRepository;
    private final ObjectProvider<TelemetryEventPublisher> telemetryEventPublisherProvider;

    public BatteryProposalServiceImpl(BatteryProposalRepository proposalRepository,
                                      HouseRepository houseRepository,
                                      UserRepository userRepository,
                                      ObjectProvider<TelemetryEventPublisher> telemetryEventPublisherProvider) {
        this.proposalRepository = proposalRepository;
        this.houseRepository = houseRepository;
        this.userRepository = userRepository;
        this.telemetryEventPublisherProvider = telemetryEventPublisherProvider;
    }

    @Override
    public BatteryProposal createProposal(BatteryProposalRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proposal request body is required");
        }
        Integer percentage = request.resolveBatteryPercentage();
        if (percentage == null || percentage < 0 || percentage > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "sellPercent (or batteryPercentage) must be between 0 and 100");
        }
        if (request.getActionType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "actionType is required");
        }
        if (request.getExecuteAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "executeAt is required");
        }
        if (request.getDescription() == null || request.getDescription().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "description is required");
        }

        House targetHouse = resolveHouse(request.getHouseId(), request.getUserId());
        User targetUser = resolveUser(request.getUserId(), targetHouse);

        String description = request.getDescription().trim();
        String reasoning = (request.getReasoning() != null && !request.getReasoning().isBlank())
                ? request.getReasoning().trim()
                : description;

        BatteryProposal proposal = new BatteryProposal(
                targetHouse,
                targetUser,
                description,
                reasoning,
                request.getActionType(),
                percentage,
                request.getExecuteAt(),
                request.resolveEstimatedProfit(),
                ProposalStatus.PENDING,
                Instant.now()
        );
        return proposalRepository.save(proposal);
    }

    @Override
    public List<BatteryProposal> findAllProposals(ProposalStatus status) {
        expireOverdueProposals();
        if (status != null) {
            return proposalRepository.findByStatusOrderByCreatedAtDesc(status);
        }
        return proposalRepository.findAllByOrderByCreatedAtDesc();
    }

    @Override
    public BatteryProposal findProposalById(Long id) {
        BatteryProposal proposal = proposalRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Battery proposal not found with id: " + id));
        return expireIfOverdue(proposal);
    }

    @Override
    public List<BatteryProposal> findProposalsByHouseId(Long houseId, ProposalStatus status) {
        if (!houseRepository.existsById(houseId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "House not found with id: " + houseId);
        }
        expireOverdueProposals();
        if (status != null) {
            return proposalRepository.findByHouseIdAndStatusOrderByCreatedAtDesc(houseId, status);
        }
        return proposalRepository.findByHouseIdOrderByCreatedAtDesc(houseId);
    }

    @Override
    public List<BatteryProposal> findProposalsByUserId(Long userId, ProposalStatus status) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "User not found with id: " + userId);
        }
        expireOverdueProposals();
        if (status != null) {
            return proposalRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status);
        }
        return proposalRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    public BatteryProposal acceptProposal(Long id) {
        BatteryProposal proposal = findProposalById(id);
        if (proposal.getStatus() == ProposalStatus.EXPIRED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cannot accept proposal " + id + " because it has already expired");
        }
        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cannot accept proposal " + id + " with status " + proposal.getStatus());
        }

        proposal.setStatus(ProposalStatus.ACCEPTED);
        BatteryProposal saved = proposalRepository.save(proposal);
        publishProposalAcceptedEvent(saved);
        return saved;
    }

    @Override
    public BatteryProposal rejectProposal(Long id) {
        BatteryProposal proposal = findProposalById(id);
        if (proposal.getStatus() == ProposalStatus.EXPIRED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cannot reject proposal " + id + " because it has already expired");
        }
        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cannot reject proposal " + id + " with status " + proposal.getStatus());
        }

        proposal.setStatus(ProposalStatus.REJECTED);
        return proposalRepository.save(proposal);
    }

    @Override
    @Scheduled(fixedRate = 60_000)
    public int expireOverdueProposals() {
        List<BatteryProposal> overdue = proposalRepository
                .findByStatusAndExecuteAtBefore(ProposalStatus.PENDING, Instant.now());
        if (overdue.isEmpty()) {
            return 0;
        }
        for (BatteryProposal proposal : overdue) {
            proposal.setStatus(ProposalStatus.EXPIRED);
        }
        proposalRepository.saveAll(overdue);
        log.info("Expired {} overdue PENDING battery proposal(s).", overdue.size());
        return overdue.size();
    }

    @Override
    public void deleteProposal(Long id) {
        BatteryProposal existing = proposalRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Battery proposal not found with id: " + id));
        proposalRepository.delete(existing);
    }

    private BatteryProposal expireIfOverdue(BatteryProposal proposal) {
        if (proposal.getStatus() == ProposalStatus.PENDING
                && proposal.getExecuteAt() != null
                && proposal.getExecuteAt().isBefore(Instant.now())) {
            proposal.setStatus(ProposalStatus.EXPIRED);
            return proposalRepository.save(proposal);
        }
        return proposal;
    }

    private House resolveHouse(Long houseId, Long userId) {
        if (houseId != null) {
            return houseRepository.findById(houseId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "House not found with id: " + houseId));
        }
        if (userId != null) {
            if (!userRepository.existsById(userId)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found with id: " + userId);
            }
            List<House> userHouses = houseRepository.findByUserId(userId);
            if (userHouses.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No house registered for user id: " + userId);
            }
            return userHouses.get(0);
        }
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Either houseId or userId must be provided");
    }

    private User resolveUser(Long userId, House targetHouse) {
        if (userId != null) {
            User requestedUser = userRepository.findById(userId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "User not found with id: " + userId));
            if (targetHouse.getUser() != null && !targetHouse.getUser().getId().equals(requestedUser.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "House " + targetHouse.getId() + " does not belong to user " + requestedUser.getId());
            }
            return requestedUser;
        }
        return targetHouse.getUser();
    }

    private void publishProposalAcceptedEvent(BatteryProposal proposal) {
        TelemetryEventPublisher publisher = telemetryEventPublisherProvider.getIfAvailable();
        if (publisher == null) {
            log.info("Proposal {} accepted in database (no TelemetryEventPublisher bean active).", proposal.getId());
            return;
        }
        ProposalAcceptedEvent event = new ProposalAcceptedEvent(
                String.valueOf(proposal.getId()),
                proposal.getHouseId(),
                proposal.getUserId(),
                proposal.getActionType(),
                proposal.getSellPercent(),
                proposal.getExecuteAt(),
                proposal.getEstimatedProfit(),
                Instant.now()
        );
        try {
            publisher.publishProposalAccepted(event);
            log.info("Published ProposalAcceptedEvent for proposal {} (house={}, action={}, pct={}%).",
                    proposal.getId(), proposal.getHouseId(), proposal.getActionType(), proposal.getSellPercent());
        } catch (Exception ex) {
            log.warn("Proposal {} accepted in database, but publishing ProposalAcceptedEvent failed: {}",
                    proposal.getId(), ex.getMessage());
        }
    }
}
