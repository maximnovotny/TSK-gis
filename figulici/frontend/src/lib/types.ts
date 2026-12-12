// Mirrors of backend API schemas. All money values are integers in haléře.

export type Availability = "in_stock" | "made_to_order" | "unavailable";
export type PlaceholderKind = "monkey" | "dragon" | "dino" | "axolotl" | "mini" | "accessory" | "bundle" | "generic";

export interface Media {
  url: string;
  alt: string;
  media_type: "image" | "video" | string;
  poster_url?: string | null;
  width?: number | null;
  height?: number | null;
}

export interface Category {
  id: number;
  slug: string;
  name: string;
  description: string;
  kind: "products" | "bundles" | string;
  accent_color: string;
  placeholder_kind: PlaceholderKind;
  product_count: number;
}

export interface ProductCard {
  id: number;
  slug: string;
  name: string;
  short_description: string;
  category: { slug: string; name: string } | null;
  character_name: string | null;
  collector_number: string | null;
  price: number;
  regular_price: number;
  reference_price: number | null;
  sale_active: boolean;
  price_varies: boolean;
  availability: Availability;
  production_days_min: number | null;
  production_days_max: number | null;
  image: Media | null;
  placeholder_kind: PlaceholderKind;
  placeholder_color: string;
  colors: { name: string; hex: string }[];
  sizes: string[];
  default_variant_id: number | null;
  variant_count: number;
  is_featured: boolean;
  is_demo: boolean;
  created_at: string;
}

export interface Variant {
  id: number;
  name: string;
  color_name: string | null;
  color_hex: string | null;
  size_label: string | null;
  price: number;
  regular_price: number;
  price_delta: number;
  reference_price: number | null;
  availability: Availability;
  is_default: boolean;
  image: Media | null;
}

export interface UpsellOffer {
  id: number;
  headline: string;
  description: string;
  price: number;
  regular_price: number;
  product: ProductCard;
}

export interface ProductDetail extends ProductCard {
  description: string;
  story: string;
  character: { slug: string; name: string; tagline: string; short_story: string } | null;
  dimensions: string;
  material: string;
  production_info: string;
  safety_info: string;
  max_per_order: number;
  media: Media[];
  variants: Variant[];
  upsells: UpsellOffer[];
  recommended: ProductCard[];
  accessories: ProductCard[];
  bundles: { slug: string; name: string; item_count: number; price: number }[];
}

export interface ProductList {
  items: ProductCard[];
  total: number;
  sizes: string[];
  price_range: { min: number; max: number } | null;
  categories: Category[];
}

export interface Bundle {
  id: number;
  slug: string;
  name: string;
  description: string;
  item_count: number;
  price: number;
  min_regular_total: number | null;
  max_regular_total: number | null;
  min_savings: number;
  max_savings: number;
  eligible: { product: ProductCard; variants: Variant[]; surcharge: number }[];
}

export interface GiftRule {
  id: number;
  name: string;
  description: string;
  threshold: number;
  gift_product: ProductCard;
}

export interface Character {
  id: number;
  slug: string;
  name: string;
  tagline: string;
  short_story: string;
  color_hex: string;
  placeholder_kind: PlaceholderKind;
  image_url: string | null;
  image_alt: string;
}

export interface CharacterDetail extends Character {
  story: string;
  animation_url: string | null;
  products: ProductCard[];
}

export interface PublicSettings {
  operator_name: string;
  operator_legal_form: string;
  operator_ico: string;
  operator_dic: string;
  operator_address: string;
  operator_registry: string;
  contact_email: string;
  contact_phone: string;
  orders_enabled: boolean;
  handover_info: string;
  shipping_info: string;
  payment_info: string;
  offer_validity_days: number;
  newsletter_enabled: boolean;
  legal_pages_reviewed: boolean;
  hero_image_url: string;
  announcement: string;
  terms_version: string;
  terms_effective_date: string;
  vat_payer: "" | "yes" | "no";
  contract_formation: "" | "on_receipt" | "on_confirmation";
  payment_due: string;
  product_safety_statement: string;
  terms_extra: string;
  returns_address: string;
  complaints_extra: string;
  retention_orders: string;
  retention_messages: string;
  processor_hosting: string;
  processor_email: string;
  third_country_transfers: string;
  about_story: string;
}

// --- cart -----------------------------------------------------------------

export interface LineError {
  code: string;
  message: string;
}

export interface QuoteComponent {
  product_id: number;
  variant_id: number | null;
  product_slug: string | null;
  title: string;
  variant_name: string | null;
  regular_unit_price: number;
  surcharge: number;
  availability: Availability;
  placeholder_kind: PlaceholderKind;
  placeholder_color: string;
  image: Media | null;
  errors: LineError[];
}

export interface QuoteLine {
  line_id: string;
  type: "product" | "bundle" | "upsell" | "gift";
  title: string;
  subtitle: string | null;
  product_id: number | null;
  product_slug: string | null;
  variant_id: number | null;
  variant_name: string | null;
  bundle_id: number | null;
  upsell_id: number | null;
  gift_rule_id: number | null;
  parent_line_id: string | null;
  quantity: number;
  max_quantity: number;
  unit_price: number;
  regular_unit_price: number;
  line_total: number;
  savings: number;
  availability: Availability;
  production_days_min: number | null;
  production_days_max: number | null;
  placeholder_kind: PlaceholderKind;
  placeholder_color: string;
  image: Media | null;
  is_demo: boolean;
  components: QuoteComponent[];
  errors: LineError[];
}

export interface GiftProgress {
  rule_id: number;
  gift_name: string;
  threshold: number;
  remaining: number;
  reached: boolean;
  percent: number;
}

export interface Quote {
  lines: QuoteLine[];
  gift: QuoteLine | null;
  gift_progress: GiftProgress | null;
  item_count: number;
  items_total: number;
  regular_total: number;
  savings_total: number;
  can_checkout: boolean;
  errors: LineError[];
  production_days_max: number | null;
}

// --- orders ---------------------------------------------------------------

export interface OrderItem {
  id: number;
  kind: string;
  product_id: number | null;
  name: string;
  variant_name: string | null;
  unit_price: number;
  regular_unit_price: number;
  surcharge: number;
  quantity: number;
  line_total: number;
  components: OrderItem[];
}

export interface PublicOrder {
  number: string;
  kind: "order" | "inquiry";
  status: string;
  status_label: string;
  inquiry_status: string | null;
  inquiry_status_label: string | null;
  created_at: string;
  first_name: string;
  delivery_method: string;
  delivery_label: string;
  payment_method: string;
  payment_label: string;
  items: OrderItem[];
  items_total: number;
  savings: number;
  shipping: number | null;
  total: number | null;
  offer_shipping: number | null;
  offer_total: number | null;
  offer_note: string;
  offer_sent_at: string | null;
  offer_valid_until: string | null;
  offer_accepted_at: string | null;
  offer_declined_at: string | null;
  can_accept_offer: boolean;
  variable_symbol: string;
  bank_account: string | null;
  is_demo: boolean;
}

export interface ApiErrorBody {
  detail: string;
  code: string;
  errors: unknown[];
}
