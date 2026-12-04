import { watchCurrentUser } from './api/authState.js';
import { syncPermissionNavigation, syncHomeCards } from './permissionNavigation.js';

export function startHomeDescriptions() {
  return watchCurrentUser({
    onUser: user => { syncPermissionNavigation(user); syncHomeCards(user); },
    onError: error => {
      syncPermissionNavigation({role: '', permissions: []});
      syncHomeCards({role: '', permissions: []});
      if (error?.response?.status === 401) window.location.assign('/login');
    },
  });
}
