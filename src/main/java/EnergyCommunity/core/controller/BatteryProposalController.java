package EnergyCommunity.core.controller;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import EnergyCommunity.core.model.BatteryProposalRequest;
import EnergyCommunity.core.service.BatteryProposalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/proposals")
public class BatteryProposalController implements BatteryProposalAPI {

    private final BatteryProposalService proposalService;

    public BatteryProposalController(BatteryProposalService proposalService) {
        this.proposalService = proposalService;
    }

    @Override
    @PostMapping
    public ResponseEntity<BatteryProposal> createProposal(@Valid @RequestBody BatteryProposalRequest request) {
        BatteryProposal created = proposalService.createProposal(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    @GetMapping
    public ResponseEntity<List<BatteryProposal>> getAllProposals(
            @RequestParam(required = false) ProposalStatus status) {
        return ResponseEntity.ok(proposalService.findAllProposals(status));
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<BatteryProposal> getProposalById(@PathVariable Long id) {
        return ResponseEntity.ok(proposalService.findProposalById(id));
    }

    @Override
    @GetMapping("/house/{houseId}")
    public ResponseEntity<List<BatteryProposal>> getProposalsByHouseId(
            @PathVariable Long houseId,
            @RequestParam(required = false) ProposalStatus status) {
        return ResponseEntity.ok(proposalService.findProposalsByHouseId(houseId, status));
    }

    @Override
    @GetMapping("/user/{userId}")
    public ResponseEntity<List<BatteryProposal>> getProposalsByUserId(
            @PathVariable Long userId,
            @RequestParam(required = false) ProposalStatus status) {
        return ResponseEntity.ok(proposalService.findProposalsByUserId(userId, status));
    }

    @Override
    @PostMapping("/{id}/accept")
    public ResponseEntity<BatteryProposal> acceptProposal(@PathVariable Long id) {
        return ResponseEntity.ok(proposalService.acceptProposal(id));
    }

    @Override
    @PostMapping("/{id}/reject")
    public ResponseEntity<BatteryProposal> rejectProposal(@PathVariable Long id) {
        return ResponseEntity.ok(proposalService.rejectProposal(id));
    }

    @Override
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProposal(@PathVariable Long id) {
        proposalService.deleteProposal(id);
        return ResponseEntity.noContent().build();
    }
}
