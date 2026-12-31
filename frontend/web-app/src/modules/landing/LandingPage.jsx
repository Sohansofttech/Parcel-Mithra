import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowDown, ArrowRight, ArrowUpRight, Bike, Box, Check, ChevronDown, Clock3,
  Leaf, MapPin, Menu, PackageCheck, ShieldCheck, Sparkles, X, Zap,
} from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { IS_DEV_DIRECT_PORTAL_MODE, MAX_TWO_WHEELER_PAYLOAD_KG, ROUTES, TWO_WHEELER_CATEGORIES } from '@/constants/appConstants';

const photo = (path, width = 1000) =>
  path.startsWith('/') ? path : `https://images.pexels.com/photos/${path}?auto=compress&cs=tinysrgb&w=${width}`;
const services = [
  { title: 'Motorcycle delivery', kind: 'MOTORCYCLE', copy: 'A nimble ride for important documents and everyday parcels.', image: '/image.png', icon: Bike, tint: 'blue' },
  { title: 'Scooter delivery', kind: 'SCOOTER', copy: 'Easy, practical city hops for the things you need there now.', image: '19699735/pexels-photo-19699735/free-photo-of-delivery-courier-on-scooter.jpeg', icon: PackageCheck, tint: 'gold' },
  { title: 'Electric delivery', kind: 'ELECTRIC_TWO_WHEELER', copy: 'A quieter, cleaner way to move your parcel through town.', image: '34263131/pexels-photo-34263131/free-photo-of-urban-delivery-rider-on-electric-scooter-in-city.png', icon: Zap, tint: 'green' },
];
const steps = [
  ['01', 'Add your locations', 'Tell us where to collect and where your parcel is headed.'],
  ['02', 'Choose your ride', 'Pick a motorcycle, scooter, or electric two-wheeler.'],
  ['03', 'Request a delivery', 'Review your details and submit your delivery request.'],
  ['04', 'Follow the journey', 'Track progress and stay in the loop as it moves.'],
];
const benefits = [
  [Clock3, 'Made for the city', 'Quick local trips that fit the pace of Bengaluru.'],
  [Sparkles, 'Straightforward fares', 'Get an estimate through the booking flow before you request.'],
  [ShieldCheck, 'Verified partners', 'Driver partners are reviewed through our onboarding process.'],
  [MapPin, 'Stay in the know', 'Delivery progress and updates, all in one place.'],
  [PackageCheck, 'Handled with care', 'Thoughtful parcel handling from pickup to drop-off.'],
  [Leaf, 'Two wheels, lighter footprint', 'Choose an electric two-wheeler for your city delivery.'],
];

function BookingPanel() {
  const [form, setForm] = useState({ pickup: '', drop: '', description: '', weight: '', vehicle: TWO_WHEELER_CATEGORIES[0].code });
  const [error, setError] = useState('');
  const selectedVehicle = TWO_WHEELER_CATEGORIES.find((category) => category.code === form.vehicle);
  const weightLimit = Math.min(MAX_TWO_WHEELER_PAYLOAD_KG, selectedVehicle?.maxPayloadKg || MAX_TWO_WHEELER_PAYLOAD_KG);
  const update = (key) => (event) => setForm((current) => ({ ...current, [key]: event.target.value }));
  function submit(event) {
    event.preventDefault();
    const weight = Number(form.weight);
    if (!form.pickup.trim() || !form.drop.trim()) return setError('Add both pickup and drop locations to continue.');
    if (!Number.isFinite(weight) || weight <= 0 || weight > weightLimit) return setError(`The selected ${selectedVehicle?.label.toLowerCase()} can carry up to ${weightLimit} kg. Enter a weight between 0.1 and ${weightLimit} kg.`);
    sessionStorage.setItem('parcelMithraDraft', JSON.stringify({ ...form, weight }));
    window.location.assign(ROUTES.CUSTOMER + '/book');
  }
  return <form onSubmit={submit} className="pm-booking" id="book">
    <div className="pm-booking-head"><div><span className="pm-eyebrow">A better way to send</span><h2>Start your delivery</h2></div><span className="pm-booking-icon"><Box size={20}/></span></div>
    <div className="pm-route-fields">
      <label className="pm-field"><span className="pm-field-icon pickup"><MapPin size={17}/></span><span className="pm-field-copy"><small>Pickup from</small><input list="pm-location-suggestions" required value={form.pickup} onChange={update('pickup')} placeholder="Enter pickup location" /></span></label>
      <span className="pm-route-line" aria-hidden="true"/><label className="pm-field"><span className="pm-field-icon drop"><MapPin size={17}/></span><span className="pm-field-copy"><small>Deliver to</small><input list="pm-location-suggestions" required value={form.drop} onChange={update('drop')} placeholder="Enter drop location" /></span></label>
    </div>
    <datalist id="pm-location-suggestions">{['Bengaluru, Karnataka', 'Indiranagar, Bengaluru', 'Koramangala, Bengaluru', 'Whitefield, Bengaluru', 'Jayanagar, Bengaluru', 'Hebbal, Bengaluru'].map((place) => <option value={place} key={place}/>)}</datalist>
    <div className="pm-form-row"><label className="pm-input-label">What are you sending?<input value={form.description} onChange={update('description')} placeholder="e.g. Documents, a small parcel" /></label><label className="pm-input-label">Package weight <span className="pm-muted">· {weightLimit} kg for this ride</span><span className="pm-weight"><input type="number" min="0.1" max={weightLimit} step="0.1" required value={form.weight} onChange={update('weight')} placeholder="0.0"/><span>kg</span></span></label></div>
    <fieldset className="pm-vehicle-select"><legend>Choose your two-wheeler</legend><div>{TWO_WHEELER_CATEGORIES.map((category, index) => { const Icon = [Bike, PackageCheck, Zap][index]; return <label className={form.vehicle === category.code ? 'pm-vehicle-option selected' : 'pm-vehicle-option'} key={category.code}><input type="radio" name="vehicle" value={category.code} checked={form.vehicle === category.code} onChange={update('vehicle')}/><Icon size={18}/><span>{category.label}</span>{form.vehicle === category.code && <Check className="pm-option-check" size={15}/>}</label>; })}</div></fieldset>
    {error && <p role="alert" className="pm-form-error">{error}</p>}
    <button className="pm-button pm-button-primary pm-estimate" type="submit">Get delivery estimate <ArrowRight size={18}/></button>
    <p className="pm-booking-note">Suggested locations are examples; route availability is confirmed in the booking flow. Platform parcel limit: {MAX_TWO_WHEELER_PAYLOAD_KG} kg.</p>
  </form>;
}

export function LandingPage() {
  const [menuOpen, setMenuOpen] = useState(false);
  const nav = [['Home', '#top'], ['How it works', '#how-it-works'], ['Services', '#services'], ['About us', '#about'], ['Contact', '#contact']];
  return <div className="pm-page" id="top">
    <header className="pm-header"><div className="pm-header-inner"><Link to={ROUTES.HOME} aria-label="Parcel Mithra home" className="inline-flex items-center"><BrandMark size="header" subtitle="Picked up. Delivered. Simplified."/></Link><button className="pm-menu-toggle" aria-label={menuOpen ? 'Close menu' : 'Open menu'} onClick={() => setMenuOpen(!menuOpen)}>{menuOpen ? <X/> : <Menu/>}</button><nav className={menuOpen ? 'pm-nav open' : 'pm-nav'}>{nav.map(([label, href]) => <a key={label} href={href} onClick={() => setMenuOpen(false)}>{label}</a>)}<div className="pm-mobile-actions"><Link className="pm-button pm-button-quiet" to={ROUTES.DRIVER_APPLY}>Become a driver <ArrowUpRight size={16}/></Link><a className="pm-button pm-button-primary" href="#book" onClick={() => setMenuOpen(false)}>Book a delivery <ArrowRight size={16}/></a></div></nav><div className="pm-header-actions"><Link to={ROUTES.DRIVER_APPLY} className="pm-driver-link">Become a driver <ArrowUpRight size={15}/></Link><a className="pm-button pm-button-primary pm-header-book" href="#book">Book a delivery <ArrowRight size={16}/></a></div></div></header>
    <main>
      <section className="pm-hero"><img className="pm-hero-photo" src="/image.png" alt="City scooter with a Parcel Mithra delivery bag"/><div className="pm-hero-shade"/><div className="pm-hero-content"><div className="pm-hero-inner"><div className="pm-hero-copy"><span className="pm-pill"><span/> BENGALURU, WE’RE ON THE WAY</span><h1>Your delivery.<br/><em>Our two-wheeler.</em><br/>Always on time.</h1><p>Fast, reliable and affordable two-wheeler delivery for your everyday needs.</p><div className="pm-hero-buttons"><a href="#book" className="pm-button pm-button-primary">Book a delivery <ArrowRight size={18}/></a><Link to={ROUTES.DRIVER_APPLY} className="pm-button pm-button-glass">Become a driver <ArrowUpRight size={17}/></Link></div><div className="pm-hero-proof"><span className="pm-proof-icon"><Bike size={18}/></span><span>Built for city deliveries</span><i/><span>Up to {MAX_TWO_WHEELER_PAYLOAD_KG} kg</span></div></div></div></div><a href="#book" className="pm-scroll-cue"><ArrowDown size={15}/> SCROLL TO GET STARTED</a><div className="pm-hero-stamp"><span>PARCEL<br/>MITHRA</span><span className="pm-stamp-dot">✳</span></div></section>
      <section className="pm-booking-wrap"><BookingPanel/></section>
      <section className="pm-services pm-section" id="services"><div className="pm-section-heading"><div><span className="pm-eyebrow">Small wheels. Big help.</span><h2>The right ride<br className="pm-heading-break"/> for every <em>little thing.</em></h2></div><p>From a document across town to a parcel across your neighbourhood, choose the two-wheeler that gets it there.</p></div><div className="pm-service-grid">{services.map(({ title, kind, copy, image, icon: Icon, tint }, index) => { const capacity = TWO_WHEELER_CATEGORIES.find((c) => c.code === kind)?.maxPayloadKg; return <article className={`pm-service-card ${tint}`} key={kind}><div className="pm-service-image" style={{ backgroundImage: `url('${photo(image, 850)}')` }}><span className="pm-service-number">0{index + 1}</span><span className="pm-service-icon"><Icon size={21}/></span></div><div className="pm-service-body"><span className="pm-eyebrow">{TWO_WHEELER_CATEGORIES.find((c) => c.code === kind)?.label} · UP TO {capacity} KG</span><h3>{title}</h3><p>{copy}</p><a href="#book" className="pm-text-link">Choose this ride <ArrowRight size={16}/></a></div></article>; })}</div></section>
      <section className="pm-how pm-section" id="how-it-works"><div className="pm-how-top"><div><span className="pm-eyebrow pm-eyebrow-light">Easy as a ride around the block</span><h2>Four steps.<br/><em>One less thing to worry about.</em></h2></div><p>From the first pin to the final hand-off, we keep your delivery moving.</p></div><div className="pm-steps">{steps.map(([number, title, copy], index) => <article className="pm-step" key={number}><div className="pm-step-top"><span>{number}</span>{index < steps.length - 1 && <span className="pm-step-dash"/>}</div><h3>{title}</h3><p>{copy}</p></article>)}</div><div className="pm-how-mark"><Bike size={19}/> PICKUP <span>───────</span> DROP-OFF</div></section>
      <section className="pm-why pm-section" id="about"><div className="pm-why-image"><div className="pm-why-photo-window"><img src="/porter.png" alt="Practical scooter fitted with a rear parcel delivery box"/><span className="pm-image-caption"><span/>Made for Bengaluru, made to move.</span></div><div className="pm-image-note"><Bike size={20}/><span>ONLY TWO WHEELS<br/><b>Always under 50 kg</b></span></div></div><div className="pm-why-copy"><span className="pm-eyebrow">A little more thoughtful</span><h2>Good things<br/>get <em>there.</em></h2><p className="pm-why-intro">We’re making local delivery feel simpler, more considered, and right at home on Bengaluru’s streets.</p><div className="pm-benefits">{benefits.map(([Icon, title, copy]) => <article key={title}><span><Icon size={17}/></span><div><h3>{title}</h3><p>{copy}</p></div></article>)}</div></div></section>
      <section className="pm-coverage pm-section"><div className="pm-coverage-orb"/><div><span className="pm-eyebrow pm-eyebrow-light">Right here at home</span><h2>Rooted in<br/><em>Bengaluru.</em></h2><p>Bengaluru is our launch market. Your pickup and drop locations are checked for availability during the booking process.</p><a href="#book" className="pm-button pm-button-light">Check your route <ArrowRight size={17}/></a></div><div className="pm-city-card"><div className="pm-map-grid"><span className="pm-map-road r1"/><span className="pm-map-road r2"/><span className="pm-map-road r3"/><span className="pm-map-road r4"/><span className="pm-map-pin"><MapPin size={19} fill="currentColor"/></span><span className="pm-map-city">BENGALURU</span><span className="pm-map-label">KARNATAKA · INDIA</span></div><div className="pm-city-card-foot"><span><span className="pm-live-dot"/> Launch market</span><span>Availability confirmed at booking</span></div></div></section>
      <section className="pm-driver"><div className="pm-driver-photo"/><div className="pm-driver-shade"/><div className="pm-driver-content"><div><span className="pm-eyebrow pm-eyebrow-light">Your ride can take you places</span><h2>Know the city.<br/><em>Make every ride count.</em></h2><p>Join a growing community of delivery partners and make Bengaluru move, one parcel at a time.</p><Link to={ROUTES.DRIVER_APPLY} className="pm-button pm-button-light">Become a driver <ArrowUpRight size={17}/></Link></div><div className="pm-driver-tag"><Bike size={18}/><span>Two-wheelers only<br/><b>Motorcycle · Scooter · Electric</b></span></div></div></section>
      <section className="pm-final-cta"><div><span className="pm-eyebrow">Your next delivery starts here</span><h2>Ready when<br/>you <em>are.</em></h2></div><a href="#book" className="pm-button pm-button-primary">Book a delivery <ArrowRight size={18}/></a><span className="pm-final-spark">✳</span></section>
    </main>
    <footer className="pm-footer" id="contact"><div className="pm-footer-main"><div className="pm-footer-brand"><BrandMark tone="light" subtitle="Picked up. Delivered. Simplified."/><p>Thoughtful two-wheeler delivery<br/>for everyday Bengaluru.</p><span className="pm-footer-weight"><Box size={15}/> Parcels up to {MAX_TWO_WHEELER_PAYLOAD_KG} kg</span></div><div className="pm-footer-col"><span>EXPLORE</span><a href="#how-it-works">How it works</a><a href="#services">Our services</a><a href="#about">About us</a><a href="#book">Book a delivery</a></div><div className="pm-footer-col"><span>BE PART OF IT</span><Link to={ROUTES.DRIVER_APPLY}>Become a driver <ArrowUpRight size={14}/></Link><Link to={ROUTES.CUSTOMER}>Customer portal <ArrowUpRight size={14}/></Link>{!IS_DEV_DIRECT_PORTAL_MODE && <Link to={ROUTES.LOGIN}>Sign in <ArrowUpRight size={14}/></Link>}<Link to={ROUTES.SUPER_ADMIN_DASHBOARD}>Operations portal <ArrowUpRight size={14}/></Link></div><div className="pm-footer-col"><span>HERE TO HELP</span><a href="mailto:support@parcelmithra.com">Customer support</a><a href="#contact">Delivery questions</a><a href="#contact">Partner support</a><span className="pm-footer-location"><MapPin size={14}/> Bengaluru, Karnataka</span></div></div><div className="pm-footer-bottom"><span>© 2026 Parcel Mithra. Made for the way Bengaluru moves.</span><span className="pm-footer-rule">Motorcycles · Scooters · Electric two-wheelers</span><a href="#top" onClick={(event) => { event.preventDefault(); window.scrollTo({ top: 0, behavior: 'smooth' }); }}>Back to top ↑</a></div></footer>
  </div>;
}
