"""Pydantic v2 schemas for API requests, responses, RBAC, and LLM outputs."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from typing import Any, Literal, Optional
from pydantic import BaseModel, EmailStr, Field, field_validator


class UserRole(str, Enum):
    BD_TEAM = "BD_TEAM"
    MARKETING_TEAM = "MARKETING_TEAM"
    SALES_MANAGER = "SALES_MANAGER"
    ADMIN = "ADMIN"


# ---------------------------------------------------------------------------
# Auth
# ---------------------------------------------------------------------------
class RegisterRequest(BaseModel):
    fullName: str = Field(min_length=2, max_length=120)
    email: EmailStr
    password: str = Field(min_length=8, max_length=128)
    role: UserRole = UserRole.BD_TEAM


class LoginRequest(BaseModel):
    email: EmailStr
    password: str = Field(min_length=1)


class UserResponse(BaseModel):
    id: int
    fullName: str
    email: EmailStr
    role: UserRole


class AuthResponse(BaseModel):
    token: str
    user: UserResponse


# ---------------------------------------------------------------------------
# Campaign / Pipeline / Scoring
# ---------------------------------------------------------------------------
class ScoringWeights(BaseModel):
    industry_category_match: int = Field(default=25, ge=0, le=100)
    pain_point_relevance: int = Field(default=25, ge=0, le=100)
    company_size_region_fit: int = Field(default=20, ge=0, le=100)
    decision_maker_availability: int = Field(default=15, ge=0, le=100)
    data_completeness_confidence: int = Field(default=15, ge=0, le=100)

    def as_dict(self) -> dict[str, int]:
        return self.model_dump()

    def validate_sum(self) -> None:
        total = sum(self.as_dict().values())
        if total != 100:
            raise ValueError(f"Scoring weights must sum to 100 (got {total}).")


class LeadCriteria(BaseModel):
    industry: str = Field(min_length=2, max_length=120)
    location: str = Field(min_length=2, max_length=120)
    companySize: Optional[str] = None
    businessCategory: Optional[str] = None
    productOrServiceDescription: Optional[str] = None
    targetRole: Optional[str] = None
    maxCompanies: int = Field(default=10, ge=1, le=50)
    scoreThreshold: int = Field(default=50, ge=0, le=100)
    weights: Optional[ScoringWeights] = None

    @field_validator("weights")
    @classmethod
    def check_weights(cls, v: Optional[ScoringWeights]) -> Optional[ScoringWeights]:
        if v is not None:
            v.validate_sum()
        return v


class PipelineRunRequest(BaseModel):
    industry: str = Field(min_length=2, max_length=120)
    location: str = Field(min_length=2, max_length=120)
    companySize: Optional[str] = None
    businessCategory: Optional[str] = None
    productOrServiceDescription: Optional[str] = None
    targetRole: Optional[str] = None
    maxCompanies: int = Field(default=10, ge=1, le=50)
    scoreThreshold: int = Field(default=50, ge=0, le=100)
    weights: Optional[ScoringWeights] = None


# ---------------------------------------------------------------------------
# Structured LLM Output Schemas (validated before storage)
# ---------------------------------------------------------------------------
class DecisionMakerEvidence(BaseModel):
    name: Optional[str] = None
    role: str
    email: Optional[str] = None
    evidenceQuote: str
    sourceUrl: str


class CompanyProfileLLM(BaseModel):
    businessSummary: str = ""
    services: list[str] = Field(default_factory=list)
    painPoints: list[str] = Field(default_factory=list)
    opportunities: list[str] = Field(default_factory=list)
    decisionMakers: list[DecisionMakerEvidence] = Field(default_factory=list)
    missingFields: list[str] = Field(default_factory=list)


class ScoringFactorLLM(BaseModel):
    factor: Literal[
        "industry_category_match",
        "pain_point_relevance",
        "company_size_region_fit",
        "decision_maker_availability",
        "data_completeness_confidence",
    ]
    normalizedValue: float = Field(ge=0.0, le=1.0)
    rationale: str
    evidenceQuotes: list[str] = Field(default_factory=list)
    sourceUrls: list[str] = Field(default_factory=list)


class ScoringOutputLLM(BaseModel):
    factors: list[ScoringFactorLLM]
    overallSummary: str = ""


class OutreachDraftLLM(BaseModel):
    subject: str
    body: str
    citedEvidence: list[str] = Field(default_factory=list)


class InjectionJudgeResult(BaseModel):
    isInjection: bool = False
    riskLevel: Literal["LOW", "MEDIUM", "HIGH"] = "LOW"
    reasons: list[str] = Field(default_factory=list)


# ---------------------------------------------------------------------------
# Lead & Outreach API DTOs
# ---------------------------------------------------------------------------
class LeadCreateRequest(BaseModel):
    companyName: str = Field(min_length=1, max_length=200)
    domain: str = Field(min_length=3, max_length=200)
    industry: Optional[str] = None
    location: Optional[str] = None
    description: Optional[str] = None
    sourceUrl: Optional[str] = None


class StatusUpdateRequest(BaseModel):
    status: Literal["NEW", "CONTACTED", "QUALIFIED", "ARCHIVED"]


class OutreachUpdateRequest(BaseModel):
    subject: Optional[str] = None
    body: Optional[str] = None
    status: Optional[Literal["PENDING", "APPROVED", "REJECTED"]] = None


class FactorScoreResponse(BaseModel):
    factor: str
    weight: int
    normalizedValue: float
    weightedPoints: float
    rationale: str
    evidenceQuotes: list[str] = Field(default_factory=list)
    sourceUrls: list[str] = Field(default_factory=list)


class OutreachResponse(BaseModel):
    id: Optional[int] = None
    subject: str = ""
    body: str = ""
    status: str = "PENDING"
    approvalRequired: bool = True
    updatedAt: Optional[datetime] = None


class LeadResponse(BaseModel):
    id: int
    companyName: str
    domain: str
    industry: Optional[str] = None
    location: Optional[str] = None
    size: Optional[str] = None
    description: Optional[str] = None
    services: list[str] = Field(default_factory=list)
    painPoints: list[str] = Field(default_factory=list)
    opportunities: list[str] = Field(default_factory=list)
    decisionMakers: list[dict[str, Any]] = Field(default_factory=list)
    missingFields: list[str] = Field(default_factory=list)
    sourceUrl: Optional[str] = None
    scrapingStatus: str = "PENDING"
    score: Optional[float] = None
    category: Optional[str] = None
    status: str = "NEW"
    qualificationStatus: str = "PENDING"
    confidenceScore: Optional[float] = None
    scoringModelVersion: str = "weighted-5factor-v1"
    factorBreakdown: list[FactorScoreResponse] = Field(default_factory=list)
    outreach: Optional[OutreachResponse] = None
    createdAt: Optional[datetime] = None


class LeadPageResponse(BaseModel):
    content: list[LeadResponse]
    totalElements: int
    totalPages: int
    page: int
    size: int


class DashboardResponse(BaseModel):
    totalCompanies: int
    qualifiedLeads: int
    hotLeads: int
    warmLeads: int
    coldLeads: int
    averageScore: float
    industries: dict[str, int]
    regions: dict[str, int] = Field(default_factory=dict)
    outreachStatuses: dict[str, int] = Field(default_factory=dict)


class ExportRequest(BaseModel):
    format: Literal["csv", "xlsx"] = "csv"
    category: Optional[Literal["ALL", "HOT", "WARM", "COLD"]] = "ALL"
    approvedOnly: bool = False
    includeEvidence: bool = True
