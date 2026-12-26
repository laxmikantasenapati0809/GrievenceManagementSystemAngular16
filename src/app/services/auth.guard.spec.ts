import { Router } from '@angular/router';
import { firstValueFrom, of } from 'rxjs';
import { AuthGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('AuthGuard', () => {
  for (const authenticated of [false, true]) {
    it(authenticated ? 'allows a signed-in user' : 'redirects a guest to login', async () => {
      const auth = jasmine.createSpyObj<AuthService>('AuthService', ['isAuthenticated']);
      auth.isAuthenticated.and.returnValue(of(authenticated));
      const router = jasmine.createSpyObj<Router>('Router', ['navigate']);
      const allowed = await firstValueFrom(new AuthGuard(auth, router).canActivate());
      expect(allowed).toBe(authenticated);
      if (authenticated) expect(router.navigate).not.toHaveBeenCalled();
      else expect(router.navigate).toHaveBeenCalledWith(['/login']);
    });
  }
});
