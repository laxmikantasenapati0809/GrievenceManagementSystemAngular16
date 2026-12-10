import { bootstrapApplication } from '@angular/platform-browser';
import { provideZoneChangeDetection } from '@angular/core';
import { CivicflowComponent } from './app/civicflow.component';
bootstrapApplication(CivicflowComponent,{providers:[provideZoneChangeDetection()]}).catch(console.error);
