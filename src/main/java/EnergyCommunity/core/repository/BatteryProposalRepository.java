package EnergyCommunity.core.repository;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface BatteryProposalRepository extends JpaRepository<BatteryProposal, Long> {
    List<BatteryProposal> findAllByOrderByCreatedAtDesc();
    List<BatteryProposal> findByStatusOrderByCreatedAtDesc(ProposalStatus status);
    List<BatteryProposal> findByHouseIdOrderByCreatedAtDesc(Long houseId);
    List<BatteryProposal> findByHouseIdAndStatusOrderByCreatedAtDesc(Long houseId, ProposalStatus status);
    List<BatteryProposal> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<BatteryProposal> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, ProposalStatus status);
    List<BatteryProposal> findByStatusAndExecuteAtBefore(ProposalStatus status, Instant cutoff);
    void deleteByHouseId(Long houseId);
    void deleteByUserId(Long userId);
}
