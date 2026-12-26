import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ManagementRoleService } from './management-role.service';

describe('ManagementRoleService', () => {
  let service: ManagementRoleService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ManagementRoleService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });
});
