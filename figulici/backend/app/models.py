"""Import every model so SQLAlchemy metadata (and Alembic) sees all tables."""

from app.admin.models import AdminSession, AdminUser
from app.catalog.models import (
    Category,
    PriceHistory,
    Product,
    ProductMedia,
    ProductRelation,
    ProductVariant,
)
from app.characters.models import Character
from app.content.models import ContactMessage, NewsletterSubscriber
from app.customers.models import Customer
from app.marketing.models import Bundle, BundleEligibility, GiftRule, Upsell
from app.notifications.models import EmailLog
from app.orders.models import Order, OrderEvent, OrderItem, OrderSequence
from app.settings.models import SiteSetting

__all__ = [
    "AdminSession",
    "AdminUser",
    "Bundle",
    "BundleEligibility",
    "Category",
    "Character",
    "ContactMessage",
    "Customer",
    "EmailLog",
    "GiftRule",
    "NewsletterSubscriber",
    "Order",
    "OrderEvent",
    "OrderItem",
    "OrderSequence",
    "PriceHistory",
    "Product",
    "ProductMedia",
    "ProductRelation",
    "ProductVariant",
    "SiteSetting",
    "Upsell",
]
