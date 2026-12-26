import { provideHttpClientTesting } from '@angular/common/http/testing';
import { AppModule } from '../../../app.module';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ManageroperationsComponent } from './manageroperations.component';

describe('ManageroperationsComponent', () => {
  let component: ManageroperationsComponent;
  let fixture: ComponentFixture<ManageroperationsComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [AppModule], providers: [provideHttpClientTesting()] });
    fixture = TestBed.createComponent(ManageroperationsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
