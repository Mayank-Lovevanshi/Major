"""Data export utilities using Pandas for CSV and Excel (XLSX) (Sec. 4.2, Fig. 3.16)."""

from __future__ import annotations

import io
from typing import Any

import pandas as pd


def leads_to_dataframe(rows: list[dict[str, Any]]) -> pd.DataFrame:
    if not rows:
        return pd.DataFrame(
            columns=[
                "id",
                "company_name",
                "domain",
                "industry",
                "location",
                "score",
                "category",
                "status",
                "qualification_status",
                "source_url",
                "outreach_status",
                "outreach_subject",
                "outreach_body",
            ]
        )
    return pd.DataFrame(rows)


def export_leads_csv(rows: list[dict[str, Any]]) -> bytes:
    df = leads_to_dataframe(rows)
    return df.to_csv(index=False).encode("utf-8")


def export_leads_xlsx(rows: list[dict[str, Any]]) -> bytes:
    df = leads_to_dataframe(rows)
    buf = io.BytesIO()
    with pd.ExcelWriter(buf, engine="openpyxl") as writer:
        df.to_excel(writer, index=False, sheet_name="Leads")
    return buf.getvalue()
