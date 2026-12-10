import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject } from 'rxjs';
import { tap } from 'rxjs/operators';
import { SessionService } from './session.service';
import { Router } from '@angular/router';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private apiUrl = '/api/auth';
  private loggedIn = new BehaviorSubject<boolean>(this.hasToken());

  constructor(private http: HttpClient, private router: Router, private session: SessionService) {}

  login(username: string, password: string): Observable<any> {
    return this.session.post<any>(`${this.apiUrl}/login`, { username, password }).pipe(
      tap(response => {
        if (response && response.id && response.username) {
          localStorage.setItem('loggedInUser', JSON.stringify({ id: response.id, username: response.username }));
          this.loggedIn.next(true);
        }
      })
    );
  }

  register(registerData: any): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/register`, registerData);
  }

  setUser(username: string, id: number): void {
    localStorage.setItem('loggedInUser', JSON.stringify({ id, username }));
    this.loggedIn.next(true);
  }

  getLoggedInUserId(): number | null {
    try {
      const user = JSON.parse(localStorage.getItem('loggedInUser') || '{}');
      return Number.isSafeInteger(user.id) && user.id > 0 ? user.id : null;
    } catch {
      return null;
    }
  }

  isAuthenticated(): Observable<boolean> {
    this.loggedIn.next(this.hasToken());
    return this.loggedIn.asObservable();
  }

  hasToken(): boolean {
    return this.getLoggedInUserId() !== null;
  }

  logout(): void {
    localStorage.removeItem('loggedInUser');
    this.loggedIn.next(false);
    this.session.logout().subscribe({next:()=>this.router.navigate(['/login']),error:()=>this.router.navigate(['/login'])});
  }
}
