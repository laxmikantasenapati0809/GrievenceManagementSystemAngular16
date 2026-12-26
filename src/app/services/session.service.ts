import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { switchMap } from 'rxjs';
@Injectable({providedIn:'root'})
export class SessionService {
 constructor(private http:HttpClient){}
 post<T>(url:string,body:unknown){return this.http.get('/api/auth/csrf').pipe(switchMap(()=>this.http.post<T>(url,body)));}
 logout(){return this.post('/api/auth/logout',{});}
}
