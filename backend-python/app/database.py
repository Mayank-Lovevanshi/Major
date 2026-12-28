"""SQLAlchemy 2.0 database engine supporting PostgreSQL (JSONB + GIN) and SQLite dev."""

from collections.abc import Generator
from sqlalchemy import create_engine, JSON
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from app.config import get_settings

settings = get_settings()

connect_args = {"check_same_thread": False} if settings.database_url.startswith("sqlite") else {}
engine = create_engine(settings.database_url, pool_pre_ping=True, connect_args=connect_args)
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

# Cross-dialect JSON column: uses native PostgreSQL JSONB in production, JSON in SQLite dev.
JSON_DOC = JSON().with_variant(JSONB(), "postgresql")


class Base(DeclarativeBase):
    pass


def get_db() -> Generator[Session, None, None]:
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db() -> None:
    """Create all tables and seed default RBAC roles from Table 4 of the report."""
    from app import models  # noqa: F401

    Base.metadata.create_all(bind=engine)
    db = SessionLocal()
    try:
        default_roles = [
            ("BD_TEAM", "Business development team: define criteria, discover leads, view details"),
            ("MARKETING_TEAM", "Marketing team: configure campaigns, generate drafts, track performance"),
            ("SALES_MANAGER", "Sales manager: analyze leads, update status, approve/reject drafts"),
            ("ADMIN", "Administrator: manage users/roles, settings, logs, and system health"),
        ]
        for role_name, description in default_roles:
            exists = db.query(models.Role).filter(models.Role.role_name == role_name).first()
            if not exists:
                db.add(models.Role(role_name=role_name, description=description))
        db.commit()
    finally:
        db.close()
