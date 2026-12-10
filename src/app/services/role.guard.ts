import { Injectable } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivate, Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { catchError, map, of } from 'rxjs';
@Injectable({providedIn:'root'})
export class RoleGuard implements CanActivate {
 constructor(private http:HttpClient,private router:Router){}
 canActivate(route:ActivatedRouteSnapshot){
 return this.http.get<{role:string}>('/api/auth/me').pipe(map(p=>p.role===route.data['role']?true:this.router.createUrlTree(['/login'])),catchError(()=>of(this.router.createUrlTree(['/login']))));
 }
}
