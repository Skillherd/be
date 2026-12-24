package com.skillherdbe.domain.auth.service;

import com.skillherdbe.domain.auth.dto.AuthExchangeResDto;
import com.skillherdbe.domain.auth.oauth.LoginCodeStore;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthExchangeService {

    private final LoginCodeStore loginCodeStore;
    private final MemberRepository memberRepository;
    private final JwtProvider jwtProvider;

    /**
     * 로그인 코드를 Skillherd 액세스 토큰으로 교환하고 임시 로그인 세션을 종료한다.
     *
     * @param session 요청의 JSESSIONID에 연결된 기존 세션
     * @param loginCode 프론트에서 제출한 로그인 교환 코드
     * @return 발급한 Skillherd 액세스 토큰
     */
    public AuthExchangeResDto exchange(HttpSession session, String loginCode) {
        log.info("[AuthExchangeService] 로그인 코드 교환 | exchange() - START");

        /*
         * 1. 로그인 코드 소비와 회원 확인
         * 같은 세션에서 유효한 교환 코드를 한 번 소비하고 연결된 회원이 존재하는지 확인한다.
         */
        Long memberId = loginCodeStore.consume(session, loginCode);
        if (!memberRepository.existsById(memberId)) {
            throw new CustomException(CommonErrorCode.NOT_FOUND);
        }

        /*
         * 2. 액세스 토큰 발급과 세션 종료
         * 토큰 발급이 끝나면 임시 세션과 그 안에 저장된 모든 속성을 제거한다.
         */
        String accessToken = jwtProvider.createAccessToken(memberId);
        session.invalidate();

        log.info("[AuthExchangeService] 로그인 코드 교환 | exchange() - END");
        return AuthExchangeResDto.create(accessToken);
    }
}
