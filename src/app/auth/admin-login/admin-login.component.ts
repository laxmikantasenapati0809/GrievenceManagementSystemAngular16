// admin-login.component.ts
import { Component, ChangeDetectionStrategy } from '@angular/core';
import { SessionService } from '../../services/session.service';
import { Router } from '@angular/router';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';

@Component({
    selector: 'app-admin-login',
    templateUrl: './admin-login.component.html',
    styleUrls: ['./admin-login.component.css'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class AdminLoginComponent {
  adminLoginForm: FormGroup;
  errorMessage: string = '';

  constructor(
    private fb: FormBuilder,
    private router: Router, private session: SessionService
  ) {
    this.adminLoginForm = this.fb.group({
      username: ['', Validators.required],
      password: ['', Validators.required]
    });
  }

  onAdminLogin() {
    const { username, password } = this.adminLoginForm.value;

    if (this.adminLoginForm.invalid) return;
    this.session.post('/api/auth/admin/login', {username,password}).subscribe({next:()=>this.router.navigate(['/admin-dashboard']),error:()=>this.errorMessage='Login failed. Check your credentials.'});
  }
}
