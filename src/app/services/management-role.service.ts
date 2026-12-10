import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { switchMap } from 'rxjs';
import { Observable } from 'rxjs';
import { ManagementRole } from 'src/app/models/ManagementRole.model';

@Injectable({
  providedIn: 'root'
})
export class ManagementRoleService {
  private apiUrl = '/api/management';  // Make sure this matches the backend API URL

  constructor(private http: HttpClient) {}

  addManagementRole(role: ManagementRole): Observable<any> {
    return this.http.get('/api/auth/csrf').pipe(switchMap(()=>this.http.post(`${this.apiUrl}/add`, role)));
  }
}
