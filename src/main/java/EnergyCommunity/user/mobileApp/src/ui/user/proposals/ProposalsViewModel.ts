import { useCallback, useEffect, useState } from 'react';
import { BatteryProposal } from '../../../domain/model/Models';
import { ProposalsDependencies } from '../../ViewModelFactory';

export interface ProposalsUiState {
  proposals: BatteryProposal[];
  historyMessages: string[];
  error: string | null;
}

export function useProposalsViewModel(
  deps: ProposalsDependencies,
  houseId: string | null | undefined,
) {
  const [state, setState] = useState<ProposalsUiState>({
    proposals: [],
    historyMessages: [],
    error: null,
  });

  useEffect(() => {
    if (!houseId) {
      setState({ proposals: [], historyMessages: [], error: null });
      return;
    }

    const unsub = deps.observeProposals.execute(houseId).subscribe((list) => {
      setState((prev) => ({ ...prev, proposals: list }));
    });

    return unsub;
  }, [deps, houseId]);

  const onAccept = useCallback(
    async (proposal: BatteryProposal) => {
      const res = await deps.accept.execute(proposal.id);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          error: null,
          historyMessages: [
            `Acceptata: "${proposal.description}" (${proposal.sellPercent}%)`,
            ...prev.historyMessages,
          ],
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps],
  );

  const onReject = useCallback(
    async (proposal: BatteryProposal) => {
      const res = await deps.reject.execute(proposal.id);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          error: null,
          historyMessages: [
            `Respinsa: "${proposal.description}"`,
            ...prev.historyMessages,
          ],
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps],
  );

  return { state, onAccept, onReject };
}
