import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import api from '../api';
import Leads from './Leads';

vi.mock('../api', () => ({
  default: { get: vi.fn() },
}));

const mockedApi = vi.mocked(api);

describe('Leads CSV export', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    vi.stubGlobal('URL', {
      createObjectURL: vi.fn(() => 'blob:leads'),
      revokeObjectURL: vi.fn(),
    });
    mockedApi.get.mockImplementation((path) => Promise.resolve({
      data: path === '/leads/export.csv' ? new Blob(['company,domain\n']) : {
        content: [], page: 0, size: 10, totalElements: 0, totalPages: 0,
      },
    }) as never);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('downloads CSV through the authenticated API client', async () => {
    render(<MemoryRouter><Leads /></MemoryRouter>);

    fireEvent.click(await screen.findByRole('button', { name: /Export CSV/ }));

    await waitFor(() => expect(mockedApi.get).toHaveBeenCalledWith(
      '/leads/export.csv',
      { responseType: 'blob' },
    ));
  });
});
