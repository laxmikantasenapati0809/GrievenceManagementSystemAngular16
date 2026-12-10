// management.service.ts
import { SessionService } from './session.service';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HttpParams } from '@angular/common/http';
import { ManagementLoginResponse } from '../models/ManagementLoginResponse';


@Injectable({
  providedIn: 'root'
})
export class ManagementService {

  private apiUrl = '/api/management';

  constructor(private http: HttpClient, private session: SessionService) { }

  // Method to send management login data to backend
  managementLogin(username: string, password: string, roleType: string): Observable<ManagementLoginResponse> {
    return this.session.post<ManagementLoginResponse>(`${this.apiUrl}/login`, { username, password, roleType });
  }

  // Method to fetch complaints filtered by roleType
  getComplaintsByRoleType(roleType: string): Observable<any[]> {
    const params = new HttpParams().set('roleType', roleType);
    return this.http.get<any[]>(`${this.apiUrl}/complaints`, { params: params });
  }
}
