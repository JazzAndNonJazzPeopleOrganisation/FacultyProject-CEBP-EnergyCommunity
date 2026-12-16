package EnergyCommunity.core.service;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import EnergyCommunity.core.model.BatteryProposalRequest;

import java.util.List;

public interface BatteryProposalService {
    BatteryProposal createProposal(BatteryProposalRequest request);
    List<BatteryProposal> findAllProposals(ProposalStatus status);
    BatteryProposal findProposalById(Long id);
    List<BatteryProposal> findProposalsByHouseId(Long houseId, ProposalStatus status);
    List<BatteryProposal> findProposalsByUserId(Long userId, ProposalStatus status);
    BatteryProposal acceptProposal(Long id);
    BatteryProposal rejectProposal(Long id);
    int expireOverdueProposals();
    void deleteProposal(Long id);
}
