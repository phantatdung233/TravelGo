interface TravelGoLogoProps {
  className?: string;
}

/**
 * Biểu tượng nhận diện TravelGo đồng bộ với ứng dụng Android (xe buýt chữ D + ghim định vị).
 */
export function TravelGoLogo({ className = 'h-6 w-6' }: TravelGoLogoProps) {
  return (
    <svg
      viewBox="0 0 48 48"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className={className}
    >
      <path
        d="M11 13C11 10.8 12.8 9 15 9H25C33.3 9 39 15.2 39 23.5C39 31.8 33.3 38 25 38H15C12.8 38 11 36.2 11 34V13Z"
        stroke="#FFFFFF"
        strokeWidth="3.4"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path
        d="M11 14.5H24.5C29.8 14.5 34 18.4 34 23.5C34 28.6 29.8 32.5 24.5 32.5H11"
        stroke="#FFFFFF"
        strokeWidth="2.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <circle cx="16.2" cy="35.2" r="1.8" fill="#FFFFFF" />
      <rect x="13.4" y="38.4" width="5.4" height="4.2" rx="2.1" fill="#FFFFFF" />
      <path
        d="M24.2 17C20.8 17 18 19.7 18 23.1C18 27.3 24.2 32.6 24.2 32.6C24.2 32.6 30.4 27.3 30.4 23.1C30.4 19.7 27.6 17 24.2 17Z"
        fill="#FF8A24"
      />
      <circle cx="24.2" cy="23.1" r="2.4" fill="#074F2D" />
    </svg>
  );
}
