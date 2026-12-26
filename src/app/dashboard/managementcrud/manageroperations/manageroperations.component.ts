import { Component, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { switchMap } from 'rxjs';
import { Router } from '@angular/router';
import { SessionService } from '../../../services/session.service';
import { Complaint } from '../../../models/complaint.model';
@Component({
    selector: 'app-manageroperations', templateUrl: './manageroperations.component.html', styleUrls: ['./manageroperations.component.css'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ManageroperationsComponent implements OnInit {
 complaints:Complaint[]=[]; roleType=''; error='';
 constructor(private http:HttpClient,private router:Router,private session:SessionService){}
 ngOnInit(){this.http.get<{roleType:string}>('/api/auth/me').subscribe({next:p=>{this.roleType=p.roleType;this.load();},error:()=>this.router.navigate(['/login'])});}
 load(){this.http.get<Complaint[]>('/api/management/complaints').subscribe({next:c=>this.complaints=c,error:()=>this.error='Unable to load complaints'});}
 onMarkResolved(id:number){this.http.get('/api/auth/csrf').pipe(switchMap(()=>this.http.put('/api/complaints/'+id+'/status',null,{params:{status:'Resolved'}}))).subscribe({next:()=>this.load(),error:()=>this.error='Unable to update complaint'});}
 logout(){this.session.logout().subscribe({next:()=>this.router.navigate(['/login']),error:()=>this.error='Logout failed'});}
}
