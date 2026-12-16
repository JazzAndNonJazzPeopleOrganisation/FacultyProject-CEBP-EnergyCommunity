package EnergyCommunity.core.repository;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface BatteryProposalRepository extends JpaRepository<BatteryProposal, Long> {
    List<BatteryProposal> findAllByOrderByCreatedAtDesc();
    List<BatteryProposal> findByStatusOrderByCreatedAtDesc(ProposalStatus status);

    @Query("SELECT p FROM BatteryProposal p WHERE p.house.id = :houseId ORDER BY p.createdAt DESC")
    List<BatteryProposal> findByHouseIdOrderByCreatedAtDesc(@Param("houseId") Long houseId);

    @Query("SELECT p FROM BatteryProposal p WHERE p.house.id = :houseId AND p.status = :status ORDER BY p.createdAt DESC")
    List<BatteryProposal> findByHouseIdAndStatusOrderByCreatedAtDesc(@Param("houseId") Long houseId, @Param("status") ProposalStatus status);

    @Query("SELECT p FROM BatteryProposal p WHERE p.user.id = :userId ORDER BY p.createdAt DESC")
    List<BatteryProposal> findByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId);

    @Query("SELECT p FROM BatteryProposal p WHERE p.user.id = :userId AND p.status = :status ORDER BY p.createdAt DESC")
    List<BatteryProposal> findByUserIdAndStatusOrderByCreatedAtDesc(@Param("userId") Long userId, @Param("status") ProposalStatus status);

    List<BatteryProposal> findByStatusAndExecuteAtBefore(ProposalStatus status, Instant cutoff);

    @Modifying
    @Query("DELETE FROM BatteryProposal p WHERE p.house.id = :houseId")
    void deleteByHouseId(@Param("houseId") Long houseId);

    @Modifying
    @Query("DELETE FROM BatteryProposal p WHERE p.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
