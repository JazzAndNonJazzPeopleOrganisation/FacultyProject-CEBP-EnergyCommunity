package EnergyCommunity.core.controller;

import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.model.BatteryProposal;
import EnergyCommunity.core.model.BatteryProposalRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Battery Proposals API", description = "Endpoints for creating, viewing, approving, and rejecting AI-generated battery optimization proposals")
@RequestMapping("/api/v1/proposals")
public interface BatteryProposalAPI {

    @Operation(summary = "Create a new PENDING battery proposal",
            description = "Persists an AI-generated battery schedule proposal in PENDING status (called by MCP Server)")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Proposal successfully created"),
            @ApiResponse(responseCode = "400", description = "Invalid proposal input data"),
            @ApiResponse(responseCode = "404", description = "Referenced house or user not found")
    })
    @PostMapping
    ResponseEntity<BatteryProposal> createProposal(@Valid @RequestBody BatteryProposalRequest request);

    @Operation(summary = "Get all battery proposals",
            description = "Retrieves all battery proposals, optionally filtered by lifecycle status (PENDING, ACCEPTED, REJECTED, EXPIRED)")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully retrieved proposals")
    })
    @GetMapping
    ResponseEntity<List<BatteryProposal>> getAllProposals(
            @Parameter(description = "Optional status filter (PENDING, ACCEPTED, REJECTED, EXPIRED)")
            @RequestParam(required = false) ProposalStatus status);

    @Operation(summary = "Get proposal by ID", description = "Retrieves a single battery proposal by its ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Proposal found"),
            @ApiResponse(responseCode = "404", description = "Proposal not found")
    })
    @GetMapping("/{id}")
    ResponseEntity<BatteryProposal> getProposalById(
            @Parameter(description = "ID of the battery proposal", required = true)
            @PathVariable Long id);

    @Operation(summary = "Get proposals by house ID",
            description = "Retrieves all proposals for a specific house, optionally filtered by status (e.g. ?status=PENDING)")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully retrieved house proposals"),
            @ApiResponse(responseCode = "404", description = "House not found")
    })
    @GetMapping("/house/{houseId}")
    ResponseEntity<List<BatteryProposal>> getProposalsByHouseId(
            @Parameter(description = "ID of the house", required = true)
            @PathVariable Long houseId,
            @Parameter(description = "Optional status filter (e.g. PENDING)")
            @RequestParam(required = false) ProposalStatus status);

    @Operation(summary = "Get proposals by user ID",
            description = "Retrieves all proposals belonging to a specific homeowner, optionally filtered by status")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully retrieved user proposals"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @GetMapping("/user/{userId}")
    ResponseEntity<List<BatteryProposal>> getProposalsByUserId(
            @Parameter(description = "ID of the user", required = true)
            @PathVariable Long userId,
            @Parameter(description = "Optional status filter (e.g. PENDING)")
            @RequestParam(required = false) ProposalStatus status);

    @Operation(summary = "Accept a PENDING battery proposal",
            description = "Transitions a PENDING proposal to ACCEPTED and publishes a ProposalAcceptedEvent to the message broker")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Proposal successfully accepted"),
            @ApiResponse(responseCode = "404", description = "Proposal not found"),
            @ApiResponse(responseCode = "409", description = "Proposal is already processed or expired")
    })
    @PostMapping("/{id}/accept")
    ResponseEntity<BatteryProposal> acceptProposal(
            @Parameter(description = "ID of the proposal to accept", required = true)
            @PathVariable Long id);

    @Operation(summary = "Reject a PENDING battery proposal",
            description = "Transitions a PENDING proposal to REJECTED")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Proposal successfully rejected"),
            @ApiResponse(responseCode = "404", description = "Proposal not found"),
            @ApiResponse(responseCode = "409", description = "Proposal is already processed or expired")
    })
    @PostMapping("/{id}/reject")
    ResponseEntity<BatteryProposal> rejectProposal(
            @Parameter(description = "ID of the proposal to reject", required = true)
            @PathVariable Long id);

    @Operation(summary = "Delete a battery proposal", description = "Deletes a battery proposal by ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Proposal successfully deleted"),
            @ApiResponse(responseCode = "404", description = "Proposal not found")
    })
    @DeleteMapping("/{id}")
    ResponseEntity<Void> deleteProposal(
            @Parameter(description = "ID of the proposal to delete", required = true)
            @PathVariable Long id);
}
