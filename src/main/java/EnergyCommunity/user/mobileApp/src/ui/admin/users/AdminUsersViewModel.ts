import { useCallback, useEffect, useState } from 'react';
import { User } from '../../../domain/model/Models';
import { AdminRepository } from '../../../domain/repository/Repositories';

export interface AdminUsersUiState {
  isLoading: boolean;
  isSubmitting: boolean;
  users: User[];
  error: string | null;
}

export function useAdminUsersViewModel(adminRepository: AdminRepository, enabled: boolean) {
  const [state, setState] = useState<AdminUsersUiState>({
    isLoading: false,
    isSubmitting: false,
    users: [],
    error: null,
  });

  const loadUsers = useCallback(async () => {
    if (!enabled) return;
    setState((prev) => ({ ...prev, isLoading: true, error: null }));
    const res = await adminRepository.listUsers();
    if (res.ok) {
      setState((prev) => ({ ...prev, isLoading: false, users: res.value }));
    } else {
      setState((prev) => ({ ...prev, isLoading: false, error: res.error.message }));
    }
  }, [adminRepository, enabled]);

  useEffect(() => {
    void loadUsers();
  }, [loadUsers]);

  const onCreateUser = useCallback(
    async (name: string, email: string, phone?: string) => {
      if (!adminRepository.createUser) return;
      setState((prev) => ({ ...prev, isSubmitting: true, error: null }));
      const res = await adminRepository.createUser({
        name: name.trim(),
        email: email.trim(),
        phone: phone?.trim() || undefined,
      });
      if (res.ok) {
        await loadUsers();
        setState((prev) => ({ ...prev, isSubmitting: false }));
      } else {
        setState((prev) => ({ ...prev, isSubmitting: false, error: res.error.message }));
      }
    },
    [adminRepository, loadUsers],
  );

  const onDeleteUser = useCallback(
    async (userId: string) => {
      if (!adminRepository.deleteUser) return;
      setState((prev) => ({ ...prev, isSubmitting: true, error: null }));
      const res = await adminRepository.deleteUser(userId);
      if (res.ok) {
        await loadUsers();
        setState((prev) => ({ ...prev, isSubmitting: false }));
      } else {
        setState((prev) => ({ ...prev, isSubmitting: false, error: res.error.message }));
      }
    },
    [adminRepository, loadUsers],
  );

  return {
    state,
    onRefresh: loadUsers,
    onCreateUser,
    onDeleteUser,
  };
}
